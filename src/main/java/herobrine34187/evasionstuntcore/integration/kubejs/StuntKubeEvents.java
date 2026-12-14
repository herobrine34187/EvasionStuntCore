package herobrine34187.evasionstuntcore.integration.kubejs;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.EventResult;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import herobrine34187.evasionstuntcore.api.event.IncomingDamageCancelledEvent;
import net.minecraft.server.level.ServerLevel;

/**
 * Script-facing event group: {@code StuntEvents.triggered / success / ended / avoided}.
 * 脚本侧事件组：{@code StuntEvents.triggered / success / ended / avoided}。
 *
 * <p>{@code triggered} and {@code success} are cancelable ({@code hasResult()}), matching
 * {@code event.cancel()} in scripts; a cancel suppresses the visual effects of that signal.
 * <p>{@code triggered}/{@code success} 可取消（{@code hasResult()}），脚本里 {@code event.cancel()}
 * 会压制该信号的特效。
 *
 * <p>{@code avoided} (added 2026-12-11) is a notification about damage someone else cancelled.
 * <p>{@code avoided}（2026-12-11 新增）是"别人取消了这次伤害"的通知。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public interface StuntKubeEvents {
    EventGroup GROUP = EventGroup.of("StuntEvents");

    EventHandler TRIGGERED = GROUP.server("triggered", () -> StuntSignalKubeEvent.class).hasResult();
    EventHandler SUCCESS = GROUP.server("success", () -> StuntSignalKubeEvent.class).hasResult();
    EventHandler ENDED = GROUP.server("ended", () -> StuntSignalKubeEvent.class);
    // Notification only: the damage is already blocked when this fires, so it cannot be cancelled.
    // 仅通知：触发时伤害已被挡下，因此不可取消。
    // Added 2026-12-11 / 2026-12-11 新增。
    EventHandler AVOIDED = GROUP.server("avoided", () -> DamageCancelledKubeEvent.class);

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

    /**
     * Forward a cancelled incoming damage to scripts as {@code StuntEvents.avoided}.
     * 把"来袭伤害被取消"转发给脚本，事件名 {@code StuntEvents.avoided}。
     *
     * <p>Registered by the KubeJS plugin on the NeoForge bus, so the core never imports KubeJS types.
     * 由 KubeJS 插件注册到 NeoForge 总线，因此核心不引用任何 KubeJS 类型。
     *
     * <p>Added 2026-12-11.
     * <p>2026-12-11 新增。
     */
    static void postAvoided(IncomingDamageCancelledEvent event) {
        AVOIDED.post(new DamageCancelledKubeEvent(event));
    }
}
