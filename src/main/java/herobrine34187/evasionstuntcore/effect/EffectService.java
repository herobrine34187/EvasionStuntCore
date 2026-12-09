package herobrine34187.evasionstuntcore.effect;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import herobrine34187.evasionstuntcore.config.EscConfig;
import herobrine34187.evasionstuntcore.network.ModPayloads;
import net.minecraft.server.level.ServerLevel;

/**
 * Turns a signal into visuals. Never allowed to break signal dispatch.
 * 把信号转成视觉表现。绝不允许它影响信号分发。
 *
 * <p>Pipeline: resolve the best spec for {@code (kind, phase, source)} -> run server layers
 * (breakwind) -> ship the resolved directive to the clients that can see the entity.
 * <p>流程：为 {@code (kind, phase, source)} 命中最优规格 -> 执行服务端层（破风）-> 把解析好的指令发给能看到该实体的客户端。
 *
 * <p>Changed 2026-12-09: now resolves specs and drives breakwind, instead of only forwarding signals.
 * <p>2026-12-09 变更：改为解析规格并驱动破风，而不再只是转发信号。
 */
public final class EffectService {
    private EffectService() {
    }

    public static void onSignal(ServerLevel level, StuntSignal signal) {
        if (!EscConfig.COMMON.effectsEnabled.get()) {
            return;
        }
        try {
            EffectSpec spec = EffectRegistry.resolve(signal.kind(), signal.phase(), signal.source());
            FxDirective directive = spec == null
                    ? FxDirective.NONE
                    : EffectBroadcast.apply(level, signal, spec);
            // Debug trace: proves at runtime which spec matched and what the clients were told.
            // 调试轨迹：运行时证明命中了哪条规格、告诉了客户端什么。
            // Added 2026-12-09 / 2026-12-09 新增。
            if (spec == null) {
                EvasionStuntCore.LOG.debug("[EvasionStuntCore] no effect spec for {}/{} from {}",
                        signal.kind(), signal.phase(), signal.source());
            } else {
                EvasionStuntCore.LOG.debug("[EvasionStuntCore] fx spec={} afterimage(count={},fade={}) screen(fov={},vignette={},fade={}) ring(alpha={},r={}->{},thickness={},fade={})",
                        spec.id(), directive.afterimageCount(), directive.afterimageFade(),
                        directive.screenFov(), directive.screenVignette(), directive.screenFade(),
                        directive.ringAlpha(), directive.ringStartRadius(), directive.ringEndRadius(),
                        directive.ringThickness(), directive.ringFadeTicks());
            }
            ModPayloads.sendFx(level, signal, directive);
        } catch (Throwable t) {
            // A visual bug must never stop gameplay signalling. / 视觉层的 bug 绝不能阻断玩法信号。
            EvasionStuntCore.LOG.error("[EvasionStuntCore] failed to dispatch FX for {}", signal, t);
        }
    }
}
