package herobrine34187.evasionstuntcore.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import herobrine34187.evasionstuntcore.api.StuntPhase;
import herobrine34187.evasionstuntcore.config.EscConfig;
import herobrine34187.evasionstuntcore.network.StuntFxPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Client-side sink for stunt FX payloads: fans every packet out to the concrete renderers.
 * 客户端特技特效入口：把每个包分发给具体的渲染器。
 *
 * <p>Changed 2026-12-09: now starts/stops afterimage trails, triggers screen FX for the local player,
 * and keeps a bounded history for debugging (the skeleton only recorded the raw sessions).
 * <p>2026-12-09 变更：开始/结束残影、为本地玩家触发屏幕特效，并保留有上限的历史用于调试
 * （骨架阶段只记录原始会话）。
 */
public final class ClientFxBridge {
    private static final int MAX_HISTORY = 64;
    private static final Deque<FxSession> HISTORY = new ArrayDeque<>();

    private ClientFxBridge() {
    }

    /** Immutable description of one received effect packet. / 一次收到的特效包的不可变描述。 */
    public record FxSession(int entityId, int kindOrdinal, StuntPhase phase, int durationTicks,
                            float dirX, float dirY, float dirZ, boolean hasAfterimage,
                            boolean hasScreen, long receivedAtMillis) {
    }

    public static void accept(StuntFxPayload payload) {
        if (!EscConfig.CLIENT.clientEffectsEnabled.get()) {
            return;
        }
        if (!EscConfig.COMMON.effectsEnabled.get()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }

        synchronized (HISTORY) {
            HISTORY.addFirst(new FxSession(
                    payload.entityId(), payload.kindOrdinal(), payload.phase(), payload.durationTicks(),
                    payload.dirX(), payload.dirY(), payload.dirZ(),
                    payload.fx() != null && payload.fx().hasAfterimage(),
                    payload.fx() != null && payload.fx().hasScreen(),
                    System.currentTimeMillis()));
            while (HISTORY.size() > MAX_HISTORY) {
                HISTORY.removeLast();
            }
        }

        if (payload.phase() == StuntPhase.END) {
            // END always closes the trail; nothing else to do. / END 总是关闭残影，其余无需处理。
            AfterimageRenderer.stop(payload.entityId());
            return;
        }

        AfterimageRenderer.start(payload);
        // Breakwind ring is world-space, so every observer that receives the packet draws its own.
        // 破风环是世界空间特效，收到包的所有观察者各自绘制。
        // Added 2026-12-09 / 2026-12-09 新增。
        WindRingRenderer.spawn(payload);

        // Screen layers are for the acting player only. / 屏幕层只作用于本体玩家。
        if (minecraft.player != null && minecraft.player.getId() == payload.entityId()) {
            ScreenFxController.trigger(payload.fx());
        }
    }

    /** Client tick fan-out. / 客户端刻的统一驱动。 */
    public static void onClientTick(ClientTickEvent.Post event) {
        AfterimageRenderer.tick();
        WindRingRenderer.tick();
        ScreenFxController.tick();
    }

    /** Snapshot for debugging. / 供调试读取的快照。 */
    public static List<FxSession> snapshot() {
        synchronized (HISTORY) {
            return new ArrayList<>(HISTORY);
        }
    }

    public static void clear() {
        synchronized (HISTORY) {
            HISTORY.clear();
        }
        AfterimageRenderer.clear();
        WindRingRenderer.clear();
        ScreenFxController.clear();
    }
}
