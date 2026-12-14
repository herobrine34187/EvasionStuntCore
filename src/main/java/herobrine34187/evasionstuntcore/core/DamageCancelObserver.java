package herobrine34187.evasionstuntcore.core;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.event.IncomingDamageCancelledEvent;
import herobrine34187.evasionstuntcore.config.EscConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Reports "someone cancelled this incoming damage" as a public event, and keeps this library's own
 * cancellations out of that report.
 * 把"这次来袭伤害被某人取消"作为公开事件报告，并把本库自己的取消从报告中剔除。
 *
 * <p>Why {@code LOWEST + receiveCanceled = true}: the event bus only stops calling listeners, it never
 * stops iterating, so a listener that opts into cancelled events is invoked after the cancelling
 * listener and can then read {@code isCanceled() == true}.
 * 为什么用 {@code LOWEST + receiveCanceled = true}：事件总线只是跳过"不接收取消"的监听器，从不中断遍历，
 * 因此显式接收取消事件的监听器会在取消者之后被调用，并能读到 {@code isCanceled() == true}。
 *
 * <p>Own cancellations are tracked by <b>object identity</b> ({@link IdentityHashMap}), not by hash code:
 * {@code Event} does not override {@code hashCode}/{@code equals}, so a plain hash would work most of the
 * time but could collide and mis-attribute someone else's cancellation to this library.
 * 自己的取消按<b>对象身份</b>记录（{@link IdentityHashMap}），不用哈希值：{@code Event} 没有覆写
 * {@code hashCode}/{@code equals}，用哈希大多能用，但一旦碰撞就会把别人的取消误判成本库的。
 *
 * <p>Added 2026-12-11.
 * <p>2026-12-11 新增。
 */
public final class DamageCancelObserver {
    /** Cancellations made by this library in the current dispatch. / 本次派发中由本库造成的取消。 */
    private static final Set<LivingIncomingDamageEvent> OWN =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /** Safety valve: a leak here would only ever cost memory, never correctness. / 安全阀：泄漏只花内存，不影响正确性。 */
    private static final int MAX_MARKED = 64;

    private DamageCancelObserver() {
    }

    /** Called by {@link InvulnerabilityManager} right after it cancels. / 由 {@link InvulnerabilityManager} 取消后调用。 */
    public static void markOwnCancellation(LivingIncomingDamageEvent event) {
        if (event == null) {
            return;
        }
        synchronized (OWN) {
            if (OWN.size() >= MAX_MARKED) {
                OWN.clear();
            }
            OWN.add(event);
        }
    }

    /**
     * Observes the tail of the damage dispatch and turns a cancellation into a public event.
     * 在伤害派发的尾部观察，把"被取消"转成公开事件。
     */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        // Always consume the marker first, so a disabled/ignoring run cannot leak entries.
        // 先消费标记，避免开关关闭或提前返回时留下条目。
        boolean own = consume(event);
        try {
            if (!EscConfig.COMMON.eventsReportCancelledDamage.get()) {
                return;
            }
            // This listener receives cancelled events too, so re-check the state instead of assuming it.
            // 本监听器也接收已取消事件，因此要复查状态而不是假定已取消。
            if (!event.isCanceled()) {
                return;
            }
            LivingEntity entity = event.getEntity();
            if (entity == null || !(entity.level() instanceof ServerLevel level)) {
                return;
            }
            IncomingDamageCancelledEvent reported = new IncomingDamageCancelledEvent(level, entity,
                    event.getSource(), event.getOriginalAmount(), event.getAmount(), own, level.getGameTime());
            NeoForge.EVENT_BUS.post(reported);
            EvasionStuntCore.LOG.debug("[EvasionStuntCore] incoming damage cancelled: entity={} src={} amount={}/{} byEsc={}",
                    entity.getId(), event.getSource().getMsgId(), event.getAmount(), event.getOriginalAmount(), own);
        } catch (Throwable t) {
            // The bus rethrows listener exceptions, which would break the whole damage dispatch.
            // 总线会重新抛出监听器异常，那会打断整条伤害派发。
            EvasionStuntCore.LOG.error("[EvasionStuntCore] damage-cancel observer threw", t);
        }
    }

    private static boolean consume(LivingIncomingDamageEvent event) {
        synchronized (OWN) {
            return OWN.remove(event);
        }
    }
}
