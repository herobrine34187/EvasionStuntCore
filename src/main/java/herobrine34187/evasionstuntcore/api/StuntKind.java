package herobrine34187.evasionstuntcore.api;

/**
 * Kind of a stunt signal. {@code GUARD} is intentionally absent (not requested).
 * 特技信号的种类。按需求不包含 {@code GUARD}。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public enum StuntKind {
    /** Dodge roll (usually with i-frames). / 翻滚闪避（通常带无敌帧）。 */
    ROLL,
    /** Generic dodge without a roll animation. / 无翻滚动作的泛用闪避。 */
    DODGE,
    /** Parry. / 弹反。 */
    PARRY;

    public static StuntKind byName(String name) {
        for (StuntKind k : values()) {
            if (k.name().equalsIgnoreCase(name)) {
                return k;
            }
        }
        return null;
    }
}
