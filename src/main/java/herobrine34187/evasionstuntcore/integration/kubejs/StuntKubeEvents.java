package herobrine34187.evasionstuntcore.integration.kubejs;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.EventResult;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import net.minecraft.server.level.ServerLevel;

/**
 * Script-facing event group: {@code StuntEvents.triggered / success / ended}.
 * 脚本侧事件组：{@code StuntEvents.triggered / success / ended}。
 *
 * <p>{@code triggered} and {@code success} are cancelable ({@code hasResult()}), matching
 * {@code event.cancel()} in scripts; a cancel suppresses the visual effects of that signal.
 * <p>{@code triggered}/{@code success} 可取消（{@code hasResult()}），脚本里 {@code event.cancel()}
 * 会压制该信号的特效。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public interface StuntKubeEvents {
    EventGroup GROUP = EventGroup.of("StuntEvents");

    EventHandler TRIGGERED = GROUP.server("triggered", () -> StuntSignalKubeEvent.class).hasResult();
    EventHandler SUCCESS = GROUP.server("success", () -> StuntSignalKubeEvent.class).hasResult();
    EventHandler ENDED = GROUP.server("ended", () -> StuntSignalKubeEvent.class);

    /**
     * Post the matching script event; returns false when a script cancelled it.
     * 触发对应脚本事件；被脚本取消时返回 false。
     */
    static boolean postSignal(ServerLevel level, StuntSignal signal) {
        EventHandler handler = switch (signal.phase()) {
            case START -> TRIGGERED;
            case SUCCESS -> SUCCESS;
            case END -> ENDED;
        };
        EventResult result = handler.post(new StuntSignalKubeEvent(level, signal));
        return result == null || !result.interruptFalse();
    }
}
