package herobrine34187.evasionstuntcore.api;

import herobrine34187.evasionstuntcore.core.SignalDispatcher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Public entry point for reporting a stunt. Server side only.
 * 上报特技的公开入口。仅服务端可用。
 *
 * <p>Created 2026-12-09: emit / emitStart / emitSuccess / emitEnd.
 * <p>2026-12-09 创建：emit / emitStart / emitSuccess / emitEnd。
 */
public final class StuntApi {
    private StuntApi() {
    }

    /**
     * Emit an arbitrary signal. Returns false when cancelled or disabled.
     * 上报任意信号。被取消或已关闭时返回 false。
     */
    public static boolean emit(ServerLevel level, StuntSignal signal) {
        requireServer(level);
        return SignalDispatcher.emit(level, signal);
    }

    /** Convenience: START with direction and duration. / 便捷：带方向与时长的 START。 */
    public static boolean emitStart(ServerLevel level, Entity entity, StuntKind kind,
                                    int durationTicks, Vec3 dir, ResourceLocation source) {
        requireServer(level);
        Vec3 d = dir == null ? Vec3.ZERO : dir;
        StuntSignal signal = new StuntSignal(
                entity.getId(), kind, StuntPhase.START, level.getGameTime(), durationTicks,
                (float) d.x, (float) d.y, (float) d.z, source, false);
        return SignalDispatcher.emit(level, signal);
    }

    /** Convenience: SUCCESS (perfect dodge / successful parry). / 便捷：SUCCESS（完美闪避/弹反成功）。 */
    public static boolean emitSuccess(ServerLevel level, Entity entity, StuntKind kind, ResourceLocation source) {
        return emitSuccess(level, entity, kind, 0, source);
    }

    /**
     * SUCCESS with an afterimage sampling window: {@code durationTicks} is only handed to the client
     * trails, it never creates a scheduled stunt (only START does that).
     * 带残影采样窗口的 SUCCESS：{@code durationTicks} 只交给客户端轨迹，不会产生调度条目（只有 START 会）。
     *
     * <p>Use this when "the hit was avoided" should leave a trail: 0 = one frozen ghost, N = N samples.
     * 当"这一下被躲开"需要拖出残影时用它：0 = 一个定格残影，N = N 次采样。
     *
     * <p>Added 2026-12-11.
     * <p>2026-12-11 新增。
     */
    public static boolean emitSuccess(ServerLevel level, Entity entity, StuntKind kind, int durationTicks,
                                      ResourceLocation source) {
        requireServer(level);
        StuntSignal signal = new StuntSignal(
                entity.getId(), kind, StuntPhase.SUCCESS, level.getGameTime(), durationTicks,
                0.0F, 0.0F, 0.0F, source, true);
        return SignalDispatcher.emit(level, signal);
    }

    /** Convenience: explicit END. / 便捷：显式 END。 */
    public static boolean emitEnd(ServerLevel level, Entity entity, StuntKind kind, ResourceLocation source) {
        requireServer(level);
        StuntSignal signal = new StuntSignal(
                entity.getId(), kind, StuntPhase.END, level.getGameTime(), 0,
                0.0F, 0.0F, 0.0F, source, false);
        return SignalDispatcher.emit(level, signal);
    }

    /**
     * Calling the API from a client level is always an authoring bug, so fail loudly.
     * 从客户端调用 API 一定是作者写错了，直接抛异常而不是静默失效。
     */
    private static void requireServer(ServerLevel level) {
        if (level == null || level.isClientSide()) {
            throw new IllegalStateException("StuntApi is server-only; got " + level);
        }
    }
}
