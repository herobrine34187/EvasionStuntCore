package herobrine34187.evasionstuntcore.effect;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import com.google.gson.JsonObject;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import herobrine34187.evasionstuntcore.config.EscConfig;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Executes the world-visible layers of a matched spec (breakwind particles + sound) on the server and
 * extracts the parameters the clients need for afterimage / screen layers.
 * 在服务端执行命中规格中"世界可见"的层（破风粒子 + 音效），并提取客户端残影/屏幕层所需参数。
 *
 * <p>Every layer is isolated: one broken layer logs a WARN and the others still run.
 * <p>每一层互相隔离：单层出错只记 WARN，其它层照常执行。
 *
 * <p>Added 2026-12-09: first real implementation of the {@code breakwind} layer (the skeleton only
 * forwarded the raw signal to clients).
 * <p>2026-12-09 新增：{@code breakwind} 层的首个真实实现（骨架阶段只把原始信号转发给客户端）。
 *
 * <p>Changed 2026-12-09: also extracts the {@code ring} layer (breakwind shockwave ring) parameters.
 * <p>2026-12-09 变更：同时提取 {@code ring} 层（破风冲击环）参数。
 */
public final class EffectBroadcast {
    private static final String DEFAULT_PARTICLE = "minecraft:sweep_attack";
    private static final String DEFAULT_SOUND = "minecraft:entity.player.attack.sweep";

    /** Warnings already printed, so a bad data pack cannot flood the log. / 已打印过的警告，避免坏数据包刷屏。 */
    private static final Set<String> WARNED = new HashSet<>();

    private EffectBroadcast() {
    }

    /**
     * Runs server-side layers and returns the client directive.
     * 执行服务端层，并返回给客户端的指令。
     */
    public static FxDirective apply(ServerLevel level, StuntSignal signal, EffectSpec spec) {
        Entity entity = level.getEntity(signal.entityId());
        if (entity == null) {
            return FxDirective.NONE;
        }

        int color = 0x66CCFF;
        float alpha = 0.0F;
        int interval = 2;
        int fade = 0;
        int count = 0;
        float fov = 0.0F;
        float vignette = 0.0F;
        int screenFade = 0;
        int ringColor = 0xFFFFFF;
        float ringAlpha = 0.0F;
        float ringStart = 1.0F;
        float ringEnd = 2.0F;
        float ringThickness = 0.3F;
        int ringSegments = 48;
        int ringGrow = 6;
        int ringFade = 8;

        for (EffectLayer layer : spec.layers()) {
            try {
                switch (layer.type()) {
                    case "afterimage" -> {
                        JsonObject p = layer.params();
                        color = parseColor(getString(p, "color", "#66CCFF"), color);
                        alpha = Mth.clamp(getFloat(p, "alpha", 0.55F), 0.0F, 1.0F);
                        interval = Mth.clamp(getInt(p, "intervalTicks", 2), 1, 20);
                        fade = Mth.clamp(getInt(p, "fadeTicks", 8), 1, 60);
                        count = Mth.clamp(getInt(p, "count", 3), 0,
                                Math.max(0, EscConfig.COMMON.afterimageMaxInstances.get()));
                    }
                    case "breakwind" -> playBreakwind(level, entity, layer.params());
                    // Breakwind shockwave ring, rendered client-side in world space.
                    // 破风冲击环，由客户端在世界空间渲染。
                    // Added 2026-12-09 / 2026-12-09 新增。
                    case "ring" -> {
                        JsonObject p = layer.params();
                        ringColor = parseColor(getString(p, "color", "#FFFFFF"), 0xFFFFFF);
                        ringAlpha = Mth.clamp(getFloat(p, "alpha", 0.35F), 0.0F, 1.0F);
                        ringStart = Mth.clamp(getFloat(p, "radiusStart", 0.6F), 0.0F, 16.0F);
                        ringEnd = Mth.clamp(getFloat(p, "radiusEnd", 2.5F), 0.0F, 32.0F);
                        ringThickness = Mth.clamp(getFloat(p, "thickness", 0.3F), 0.01F, 2.0F);
                        ringSegments = Mth.clamp(getInt(p, "segments", 48), 3, 128);
                        ringGrow = Mth.clamp(getInt(p, "growTicks", 6), 1, 40);
                        ringFade = Mth.clamp(getInt(p, "fadeTicks", 8), 1, 60);
                    }
                    case "screen" -> {
                        JsonObject p = layer.params();
                        fov = Mth.clamp(getFloat(p, "fovPunch", 6.0F), -30.0F, 30.0F);
                        vignette = Mth.clamp(getFloat(p, "vignette", 0.25F), 0.0F, 1.0F);
                        screenFade = Mth.clamp(getInt(p, "fadeTicks", 6), 1, 60);
                    }
                    default -> warnOnce("layer:" + layer.type(),
                            "[EvasionStuntCore] unknown effect layer type '{}' in spec {}",
                            layer.type(), spec.id());
                }
            } catch (Throwable t) {
                // One broken layer must not break the others or the signal. / 单层出错不能影响其它层或信号。
                EvasionStuntCore.LOG.warn("[EvasionStuntCore] effect layer '{}' of {} failed: {}",
                        layer.type(), spec.id(), t.toString());
            }
        }

        return new FxDirective(color, alpha, interval, fade, count, fov, vignette, screenFade,
                ringColor, ringAlpha, ringStart, ringEnd, ringThickness, ringSegments, ringGrow, ringFade);
    }

    /**
     * Breakwind: particles + sound, visible to nearby players only.
     * 破风：粒子 + 音效，只对附近玩家可见。
     *
     * <p>The {@code at} key is informational in the MVP: a layer always fires with the phase that matched
     * the spec, because one spec is already bound to exactly one phase.
     * <p>{@code at} 在 MVP 中只作文档用途：层总是随命中规格的那个相位触发，因为一个规格已绑定单一相位。
     */
    private static void playBreakwind(ServerLevel level, Entity entity, JsonObject p) {
        Vec3 pos = entity.position().add(0.0, entity.getBbHeight() * 0.5, 0.0);

        String particleId = getString(p, "particle", DEFAULT_PARTICLE);
        int count = Mth.clamp(getInt(p, "count", 12), 0, 256);
        double spread = Mth.clamp(getDouble(p, "spread", 0.35), 0.0, 4.0);
        double speed = Mth.clamp(getDouble(p, "speed", 0.05), 0.0, 2.0);
        if (count > 0) {
            sendParticles(level, particleId, pos, count, spread, speed);
        }

        String soundId = getString(p, "sound", DEFAULT_SOUND);
        // Global mute switch, so a server can keep particles/rings but drop every breakwind sound
        // without editing each data pack spec.
        // 全局静音开关：服务端可以保留粒子/环，只关掉所有破风音效，而不用逐个改数据包规格。
        // Added 2026-12-11 / 2026-12-11 新增。
        if (!EscConfig.COMMON.breakwindSound.get()) {
            return;
        }
        if (!soundId.isBlank() && !"none".equalsIgnoreCase(soundId)) {
            playSound(level, soundId, pos,
                    Mth.clamp(getFloat(p, "volume", 0.8F), 0.0F, 4.0F),
                    Mth.clamp(getFloat(p, "pitch", 1.0F), 0.5F, 2.0F));
        }
    }

    /**
     * Send particles to every player inside {@code effects.broadcast_radius}.
     * 把粒子发给 {@code effects.broadcast_radius} 半径内的所有玩家。
     *
     * <p>Vanilla {@code ServerLevel#sendParticles} hard-caps the non-long-distance case at 32 blocks,
     * so the packet is built once and sent manually to honour the configured radius.
     * <p>原版 {@code ServerLevel#sendParticles} 在非远距离模式下硬限制 32 格，
     * 因此这里自己构造一次包并按配置半径手动发送。
     */
    private static void sendParticles(ServerLevel level, String particleId, Vec3 pos, int count, double spread, double speed) {
        ResourceLocation id = ResourceLocation.tryParse(particleId);
        if (id == null) {
            warnOnce("particle:" + particleId, "[EvasionStuntCore] invalid particle id '{}'", particleId);
            return;
        }
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.get(id);
        if (!(type instanceof ParticleOptions options)) {
            warnOnce("particle:" + particleId, "[EvasionStuntCore] unknown particle '{}' (skipped)", particleId);
            return;
        }

        ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(
                options, false, pos.x, pos.y, pos.z,
                (float) spread, (float) spread, (float) spread, (float) speed, count);

        double radius = EscConfig.COMMON.broadcastRadius.get();
        double radiusSqr = radius * radius;
        int receivers = 0;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(pos.x, pos.y, pos.z) <= radiusSqr) {
                player.connection.send(packet);
                receivers++;
            }
        }
        // Debug trace: the particle id resolved and how many clients were notified.
        // 调试轨迹：粒子 id 解析成功，以及通知了多少客户端。
        // Added 2026-12-09 / 2026-12-09 新增。
        EvasionStuntCore.LOG.debug("[EvasionStuntCore] breakwind particles {} x{} at ({},{},{}) -> {} client(s)",
                particleId, count, pos.x, pos.y, pos.z, receivers);
    }

    private static void playSound(ServerLevel level, String soundId, Vec3 pos, float volume, float pitch) {
        ResourceLocation id = ResourceLocation.tryParse(soundId);
        if (id == null) {
            warnOnce("sound:" + soundId, "[EvasionStuntCore] invalid sound id '{}'", soundId);
            return;
        }
        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(id);
        if (sound == null) {
            warnOnce("sound:" + soundId, "[EvasionStuntCore] unknown sound event '{}' (skipped)", soundId);
            return;
        }
        // A null player means "send to everyone in range". / null 表示广播给范围内的所有人。
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
        // Debug trace: the sound id resolved and playback was requested.
        // 调试轨迹：音效 id 解析成功且已请求播放。
        // Added 2026-12-09 / 2026-12-09 新增。
        EvasionStuntCore.LOG.debug("[EvasionStuntCore] breakwind sound {} vol={} pitch={} at ({},{},{})",
                soundId, volume, pitch, pos.x, pos.y, pos.z);
    }

    private static void warnOnce(String key, String message, Object... args) {
        synchronized (WARNED) {
            if (!WARNED.add(key)) {
                return;
            }
        }
        EvasionStuntCore.LOG.warn(message, args);
    }

    /** Parses {@code #RRGGBB} / {@code RRGGBB} / {@code 0xRRGGBB}, falling back on error. / 解析颜色，失败时回退。 */
    private static int parseColor(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String hex = raw.trim().toLowerCase(Locale.ROOT);
        if (hex.startsWith("#")) {
            hex = hex.substring(1);
        } else if (hex.startsWith("0x")) {
            hex = hex.substring(2);
        }
        try {
            return Integer.parseInt(hex, 16) & 0xFFFFFF;
        } catch (NumberFormatException ex) {
            warnOnce("color:" + raw, "[EvasionStuntCore] invalid color '{}' (using default)", raw);
            return fallback;
        }
    }

    private static String getString(JsonObject object, String key, String fallback) {
        if (object != null && object.has(key) && object.get(key).isJsonPrimitive()) {
            return object.get(key).getAsString();
        }
        return fallback;
    }

    private static int getInt(JsonObject object, String key, int fallback) {
        if (object != null && object.has(key) && object.get(key).isJsonPrimitive()) {
            return object.get(key).getAsInt();
        }
        return fallback;
    }

    private static float getFloat(JsonObject object, String key, float fallback) {
        if (object != null && object.has(key) && object.get(key).isJsonPrimitive()) {
            return object.get(key).getAsFloat();
        }
        return fallback;
    }

    private static double getDouble(JsonObject object, String key, double fallback) {
        if (object != null && object.has(key) && object.get(key).isJsonPrimitive()) {
            return object.get(key).getAsDouble();
        }
        return fallback;
    }
}
