package herobrine34187.evasionstuntcore.api;

/**
 * Lifecycle phase of a stunt signal.
 * 特技信号的生命周期相位。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public enum StuntPhase {
    /** Action started; {@code durationTicks} is meaningful. / 动作开始；此时 durationTicks 有效。 */
    START,
    /** The action actually avoided/negated something. / 该动作真的躲开/架住了伤害。 */
    SUCCESS,
    /** Action finished (fired by the expiry scheduler). / 动作结束（由到期调度触发）。 */
    END
}
