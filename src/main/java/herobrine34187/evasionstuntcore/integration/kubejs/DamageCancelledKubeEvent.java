package herobrine34187.evasionstuntcore.integration.kubejs;

import dev.latvian.mods.kubejs.event.KubeEvent;
import herobrine34187.evasionstuntcore.api.event.IncomingDamageCancelledEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * KubeJS view of {@link IncomingDamageCancelledEvent}. Getters become script properties
 * ({@code event.entity}, {@code event.amount}, {@code event.byEvasionStuntCore}, ...).
 * {@link IncomingDamageCancelledEvent} 在 KubeJS 中的视图。getter 会变成脚本属性。
 *
 * <p>Read "被取消" as a fact, not as "被躲开": a script still has to combine it with the acting mod's
 * own state (for example hdam's roll window) before reporting a {@code SUCCESS} signal.
 * 注意「被取消」是事实，不等于「被躲开」：脚本仍要结合动作模组自己的状态（例如 hdam 的翻滚窗口）
 * 才能上报 {@code SUCCESS} 信号。
 *
 * <p>Added 2026-12-11.
 * <p>2026-12-11 新增。
 */
public class DamageCancelledKubeEvent implements KubeEvent {
    private final IncomingDamageCancelledEvent event;

    public DamageCancelledKubeEvent(IncomingDamageCancelledEvent event) {
        this.event = event;
    }

    /** Raw API event, for mods that want the object instead of the flattened getters. / 原始 API 事件。 */
    public IncomingDamageCancelledEvent getEvent() {
        return event;
    }

    /** The entity that did not take the hit. / 没有吃到这次伤害的实体。 */
    public LivingEntity getEntity() {
        return event.getEntity();
    }

    public int getEntityId() {
        return event.getEntity().getId();
    }

    /** Attacking entity, or {@code null} when the damage has no owner. / 攻击者，无归属时为 null。 */
    public Entity getAttacker() {
        return event.getSource().getEntity();
    }

    /** Damage message id, e.g. {@code mob} / {@code player}. / 伤害消息 id，例如 mob、player。 */
    public String getSource() {
        return event.getSource().getMsgId();
    }

    /** Damage type id, e.g. {@code minecraft:mob_attack}. / 伤害类型 id，例如 minecraft:mob_attack。 */
    public String getDamageType() {
        return event.getSource().typeHolder().unwrapKey()
                .map(key -> key.location().toString())
                .orElse("unknown");
    }

    /** Amount as seen at the end of the dispatch. / 派发结束时看到的伤害值。 */
    public float getAmount() {
        return event.getAmount();
    }

    /** Amount before any listener touched it. / 未被任何监听器改动前的伤害值。 */
    public float getOriginalAmount() {
        return event.getOriginalAmount();
    }

    /** True when the cancellation came from this library's own invulnerability window. / 本库无敌窗口造成的取消为 true。 */
    public boolean isByEvasionStuntCore() {
        return event.isByEvasionStuntCore();
    }

    public long getGameTick() {
        return event.getGameTick();
    }

    /** Convenience for scripts: the dimension id, so a script can filter without touching Java types. / 便捷的维度 id。 */
    public String getLevelId() {
        return event.getLevel().dimension().location().toString();
    }
}
