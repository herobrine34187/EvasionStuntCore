package herobrine34187.evasionstuntcore.client;

import net.neoforged.neoforge.common.NeoForge;

/**
 * Registers the client-only game-bus listeners. Never loaded on a dedicated server.
 * 注册仅客户端的游戏总线监听器。专用服务端永远不会加载本类。
 *
 * <p>Added 2026-12-09: client FX wiring (afterimage, screen FX, tick fan-out).
 * <p>2026-12-09 新增：客户端特效接线（残影、屏幕特效、刻驱动）。
 */
public final class ClientSetup {
    private ClientSetup() {
    }

    /** Called from the mod constructor behind a {@code Dist.CLIENT} check. / 由模组构造器在 {@code Dist.CLIENT} 判断后调用。 */
    public static void init() {
        NeoForge.EVENT_BUS.addListener(ClientFxBridge::onClientTick);
        NeoForge.EVENT_BUS.addListener(AfterimageRenderer::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(WindRingRenderer::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(ScreenFxController::onComputeFov);
        NeoForge.EVENT_BUS.addListener(ScreenFxController::onRenderGui);
    }
}
