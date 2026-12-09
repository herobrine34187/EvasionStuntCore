package herobrine34187.evasionstuntcore.core;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import net.minecraft.server.level.ServerLevel;

/**
 * Optional script-engine hook. The core never references KubeJS classes; the KubeJS plugin installs
 * its own implementation at load time, so the lib works with or without KubeJS.
 * 可选的脚本引擎钩子。核心不引用任何 KubeJS 类；由 KubeJS 插件在加载时安装实现，
 * 因此本库有无 KubeJS 都能工作。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public final class ScriptHooks {
    /** Returns false when a script cancelled the signal (FX must then be suppressed). / 返回 false 表示脚本取消了信号（此时不应播特效）。 */
    public interface SignalHook {
        boolean onSignal(ServerLevel level, StuntSignal signal);
    }

    private static final SignalHook NOOP = (level, signal) -> true;

    private static volatile SignalHook signalHook = NOOP;

    private ScriptHooks() {
    }

    /** Installed by the KubeJS plugin; passing null restores the no-op hook. / 由 KubeJS 插件安装；传 null 恢复空实现。 */
    public static void setSignalHook(SignalHook hook) {
        signalHook = hook == null ? NOOP : hook;
    }

    public static boolean hasHook() {
        return signalHook != NOOP;
    }

    /**
     * Fire the script hook. A broken script must never break gameplay signalling.
     * 触发脚本钩子。脚本出错绝不能破坏玩法信号。
     */
    public static boolean fire(ServerLevel level, StuntSignal signal) {
        try {
            return signalHook.onSignal(level, signal);
        } catch (Throwable t) {
            EvasionStuntCore.LOG.error("[EvasionStuntCore] script hook threw for {}", signal, t);
            return true;
        }
    }
}
