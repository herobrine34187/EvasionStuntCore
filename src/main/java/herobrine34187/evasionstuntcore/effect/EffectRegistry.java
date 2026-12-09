package herobrine34187.evasionstuntcore.effect;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.StuntKind;
import herobrine34187.evasionstuntcore.api.StuntPhase;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Loads effect specs from every namespace's {@code effects/} directory (so P2 can ship its own defaults).
 * 从所有命名空间的 {@code effects/} 目录加载特效规格（因此 P2 可自带默认规则）。
 *
 * <p>Reloadable via {@code /reload}; a broken file only disables that file.
 * <p>通过 {@code /reload} 重载；单个文件损坏只影响该文件。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public final class EffectRegistry implements PreparableReloadListener {
    private static final String DIRECTORY = "effects";

    public static final EffectRegistry INSTANCE = new EffectRegistry();

    private static volatile List<EffectSpec> specs = List.of();

    private EffectRegistry() {
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(INSTANCE);
    }

    /** Currently loaded specs (highest priority first). / 当前已加载的规格（优先级高在前）。 */
    public static List<EffectSpec> specs() {
        return specs;
    }

    /** Best matching spec, or null. / 最佳匹配规格，可能为 null。 */
    public static EffectSpec resolve(StuntKind kind, StuntPhase phase, ResourceLocation source) {
        for (EffectSpec spec : specs) {
            if (spec.matches(kind, phase, source)) {
                return spec;
            }
        }
        return null;
    }

    @Override
    public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resourceManager,
                                          ProfilerFiller preparationsProfiler, ProfilerFiller reloadProfiler,
                                          Executor backgroundExecutor, Executor gameExecutor) {
        return CompletableFuture
                .supplyAsync(() -> parse(resourceManager), backgroundExecutor)
                .thenCompose(barrier::wait)
                .thenAcceptAsync(loaded -> specs = loaded, gameExecutor);
    }

    /** Parse synchronously (also used by the debug command). / 同步解析（调试命令也用它）。 */
    public static int reloadNow(ResourceManager resourceManager) {
        List<EffectSpec> loaded = parse(resourceManager);
        specs = loaded;
        return loaded.size();
    }

    private static List<EffectSpec> parse(ResourceManager resourceManager) {
        Map<ResourceLocation, Resource> files;
        try {
            files = resourceManager.listResources(DIRECTORY, path -> path.getPath().endsWith(".json"));
        } catch (Throwable t) {
            EvasionStuntCore.LOG.error("[EvasionStuntCore] failed to list effect specs", t);
            return List.of();
        }

        List<EffectSpec> out = new ArrayList<>();
        Map<ResourceLocation, Resource> sorted = new HashMap<>(files);
        for (Map.Entry<ResourceLocation, Resource> entry : sorted.entrySet()) {
            ResourceLocation fileId = entry.getKey();
            try (InputStreamReader reader = new InputStreamReader(entry.getValue().open(), StandardCharsets.UTF_8)) {
                JsonElement root = JsonParser.parseReader(reader);
                if (!root.isJsonObject()) {
                    EvasionStuntCore.LOG.warn("[EvasionStuntCore] {} is not a JSON object, skipped", fileId);
                    continue;
                }
                EffectSpec spec = parseSpec(fileId, root.getAsJsonObject());
                if (spec != null) {
                    out.add(spec);
                }
            } catch (Throwable t) {
                EvasionStuntCore.LOG.warn("[EvasionStuntCore] failed to parse effect spec {}: {}", fileId, t.toString());
            }
        }

        out.sort(Comparator.comparingInt(EffectSpec::priority).reversed());
        EvasionStuntCore.LOG.info("[EvasionStuntCore] loaded {} effect spec(s)", out.size());
        return List.copyOf(out);
    }

    private static EffectSpec parseSpec(ResourceLocation fileId, JsonObject root) {
        JsonObject trigger = root.has("trigger") && root.get("trigger").isJsonObject()
                ? root.getAsJsonObject("trigger") : new JsonObject();

        String kindName = trigger.has("kind") ? trigger.get("kind").getAsString() : "";
        StuntKind kind = StuntKind.byName(kindName);
        if (kind == null) {
            EvasionStuntCore.LOG.warn("[EvasionStuntCore] {} has unknown kind '{}', skipped", fileId, kindName);
            return null;
        }

        String phaseName = trigger.has("phase") ? trigger.get("phase").getAsString() : "START";
        StuntPhase phase;
        try {
            phase = StuntPhase.valueOf(phaseName.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            EvasionStuntCore.LOG.warn("[EvasionStuntCore] {} has unknown phase '{}', skipped", fileId, phaseName);
            return null;
        }

        String source = trigger.has("source") ? trigger.get("source").getAsString() : "*";
        int priority = root.has("priority") ? root.get("priority").getAsInt() : 0;

        List<EffectLayer> layers = new ArrayList<>();
        if (root.has("layers") && root.get("layers").isJsonArray()) {
            for (JsonElement layerElement : root.getAsJsonArray("layers")) {
                if (!layerElement.isJsonObject()) {
                    continue;
                }
                JsonObject layerObject = layerElement.getAsJsonObject();
                String type = layerObject.has("type") ? layerObject.get("type").getAsString() : "";
                if (type.isEmpty()) {
                    continue;
                }
                layers.add(new EffectLayer(type, layerObject));
            }
        }

        // Spec id: strip "effects/" prefix and ".json" suffix -> namespace:name
        // 规格 id：去掉 "effects/" 前缀与 ".json" 后缀 -> 命名空间:名字
        String path = fileId.getPath();
        if (path.startsWith(DIRECTORY + "/")) {
            path = path.substring(DIRECTORY.length() + 1);
        }
        if (path.endsWith(".json")) {
            path = path.substring(0, path.length() - 5);
        }
        ResourceLocation specId = ResourceLocation.fromNamespaceAndPath(fileId.getNamespace(), path);

        return new EffectSpec(specId, kind, phase, source, priority, List.copyOf(layers));
    }
}
