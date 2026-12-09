package herobrine34187.evasionstuntcore.core;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.StuntKind;
import herobrine34187.evasionstuntcore.api.StuntPhase;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import herobrine34187.evasionstuntcore.api.event.StuntEndedEvent;
import herobrine34187.evasionstuntcore.api.event.StuntSignalEvent;
import herobrine34187.evasionstuntcore.config.EscConfig;
import herobrine34187.evasionstuntcore.effect.EffectService;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Validates, de-duplicates, posts and schedules stunt signals.
 * 校验、去重、post 与调度特技信号。
 *
 * <p>Only ACTIVE signals are iterated per tick (never all entities).
 * <p>每 tick 只遍历"活跃信号"，绝不遍历全体实体。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public final class SignalDispatcher {
    private static final Map<Long, ActiveStunt> ACTIVE = new HashMap<>();
    private static final Map<Long, Long> LAST_EMIT_TICK = new HashMap<>();

    private SignalDispatcher() {
    }

    private record ActiveStunt(ServerLevel level, StuntSignal signal, long endTick) {
    }

    /**
     * Returns false when disabled or cancelled by a listener.
     * 被关闭或被监听器取消时返回 false。
     */
    public static boolean emit(ServerLevel level, StuntSignal signal) {
        if (!EscConfig.COMMON.signalsEnabled.get()) {
            return false;
        }
        long now = level.getGameTime();
        long key = key(signal.entityId(), signal.kind(), signal.phase());

        // Same entity + kind + phase inside one tick is a script jitter, not a new event.
        // 同一实体同种类同相位在同一 tick 内重复，视为脚本抖动而非新事件。
        Long last = LAST_EMIT_TICK.get(key);
        if (last != null && last == now) {
            return true;
        }
        LAST_EMIT_TICK.put(key, now);

        StuntSignalEvent event = new StuntSignalEvent(level, signal);
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            return false;
        }

        // Scripts get the final veto: cancelling there suppresses FX but not the Java event above.
        // 脚本拥有最终否决权：在脚本里取消只压制特效，不影响上面的 Java 事件。
        if (!ScriptHooks.fire(level, signal)) {
            return false;
        }

        EffectService.onSignal(level, signal);

        if (signal.phase() == StuntPhase.START) {
            ACTIVE.put(key(signal.entityId(), signal.kind(), null),
                    new ActiveStunt(level, signal, now + Math.max(0, signal.durationTicks())));
        } else if (signal.phase() == StuntPhase.END) {
            ACTIVE.remove(key(signal.entityId(), signal.kind(), null));
        }
        return true;
    }

    /**
     * Fires {@link StuntEndedEvent} for expired stunts.
     * 为到期的特技触发 {@link StuntEndedEvent}。
     */
    public static void onServerTick(ServerTickEvent.Post event) {
        try {
            if (ACTIVE.isEmpty()) {
                pruneIfHuge();
                return;
            }
            Iterator<Map.Entry<Long, ActiveStunt>> it = ACTIVE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Long, ActiveStunt> entry = it.next();
                ActiveStunt active = entry.getValue();
                if (active.level().getGameTime() >= active.endTick()) {
                    it.remove();
                    StuntSignal ended = active.signal().withPhase(StuntPhase.END);
                    NeoForge.EVENT_BUS.post(new StuntEndedEvent(active.level(), ended));
                    // Scripts must see the expiry too, otherwise `StuntEvents.ended` would only fire for
                    // explicit END emissions. The END script handler is not cancellable, so the result is ignored.
                    // 脚本也必须收到到期事件，否则 `StuntEvents.ended` 只在显式 END 时触发。
                    // END 的脚本处理器不可取消，因此忽略返回值。
                    // Fixed 2026-12-09 / 2026-12-09 修正。
                    ScriptHooks.fire(active.level(), ended);
                }
            }
            pruneIfHuge();
        } catch (Throwable t) {
            EvasionStuntCore.LOG.error("[EvasionStuntCore] signal tick handler threw", t);
        }
    }

    private static void pruneIfHuge() {
        if (LAST_EMIT_TICK.size() > 2048) {
            LAST_EMIT_TICK.clear();
        }
    }

    private static long key(int entityId, StuntKind kind, StuntPhase phase) {
        long k = ((long) entityId & 0xFFFFFFFFL) << 12;
        k |= (long) kind.ordinal() << 2;
        k |= phase == null ? 0L : (long) phase.ordinal();
        return k;
    }
}
