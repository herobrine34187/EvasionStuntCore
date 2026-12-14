package herobrine34187.evasionstuntcore.api.event;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;

/**
 * Fired (server only) when an incoming damage event was cancelled by someone, observed after every
 * other listener had its say.
 * 当一次来袭伤害被"某人"取消后触发（仅服务端），此刻所有其它监听器都已表态。
 *
 * <p>This is a <b>fact notification, not a decision point</b>: it is not cancellable and the damage is
 * already blocked when it fires. "Cancelled" also does not mean "dodged" - the cancellation may come
 * from another dodge mod, from a shield/creative-mode rule or from a script. Deciding that the hit was
 * avoided by a roll/parry belongs to the caller: combine this with the acting mod's own state
 * (e.g. hdam's roll window) and then report a {@code SUCCESS} signal.
 * 这是<b>事实通知，而非决策点</b>：不可取消，触发时伤害已被挡下。"被取消"也不等于"被躲开"——
 * 取消可能来自别的闪避模组、盾牌/创造模式规则或脚本。判定"这一下被翻滚/弹反躲开"属于调用方：
 * 把本事件与动作模组自己的状态（例如 hdam 的翻滚窗口）结合，再上报 {@code SUCCESS} 信号。
 *
 * <p>{@link #isByEvasionStuntCore()} marks the cancellations this library made itself via
 * {@code InvulnerabilityApi}, so integrations do not mistake their own i-frames for a dodge.
 * <p>{@link #isByEvasionStuntCore()} 标记本库自己经 {@code InvulnerabilityApi} 造成的取消，
 * 以免接入方把自己的无敌帧误当成一次躲闪。
 *
 * <p>Known limit / 已知限制: a mod that cancels at {@code EventPriority.LOWEST} and registers after
 * this library can be missed, because this event is posted from a {@code LOWEST} listener as well.
 * 在同一 {@code LOWEST} 优先级上、比本库更晚注册的取消方会被漏掉（本事件也从 {@code LOWEST} 监听器派发）。
 *
 * <p>Added 2026-12-11.
 * <p>2026-12-11 新增。
 */
public class IncomingDamageCancelledEvent extends Event {
    private final ServerLevel level;
    private final LivingEntity entity;
    private final DamageSource source;
    private final float originalAmount;
    private final float amount;
    private final boolean byEvasionStuntCore;
    private final long gameTick;

    public IncomingDamageCancelledEvent(ServerLevel level, LivingEntity entity, DamageSource source,
                                        float originalAmount, float amount, boolean byEvasionStuntCore,
                                        long gameTick) {
        this.level = level;
        this.entity = entity;
        this.source = source;
        this.originalAmount = originalAmount;
        this.amount = amount;
        this.byEvasionStuntCore = byEvasionStuntCore;
        this.gameTick = gameTick;
    }

    public ServerLevel getLevel() {
        return level;
    }

    /** The entity whose damage was cancelled. / 被取消伤害的实体。 */
    public LivingEntity getEntity() {
        return entity;
    }

    /** Damage source of the cancelled hit. / 被取消那一下的伤害来源。 */
    public DamageSource getSource() {
        return source;
    }

    /** Amount before any listener touched it. / 未被任何监听器改动前的伤害值。 */
    public float getOriginalAmount() {
        return originalAmount;
    }

    /** Amount as seen at the end of the dispatch. / 派发结束时看到的伤害值。 */
    public float getAmount() {
        return amount;
    }

    /** True when this library's own invulnerability window blocked the hit. / 本库无敌窗口挡下的为 true。 */
    public boolean isByEvasionStuntCore() {
        return byEvasionStuntCore;
    }

    /** Server game time when the cancellation was observed. / 观察到取消时的服务端 gameTime。 */
    public long getGameTick() {
        return gameTick;
    }
}
