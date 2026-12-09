package herobrine34187.evasionstuntcore.api;

import net.minecraft.resources.ResourceLocation;

/**
 * Immutable stunt signal. Built on the server (authoritative) and broadcast to clients for FX.
 * 不可变特技信号。由服务端（权威）构造，并广播到客户端用于特效。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public record StuntSignal(
        int entityId,
        StuntKind kind,
        StuntPhase phase,
        long startTick,
        int durationTicks,
        float dirX,
        float dirY,
        float dirZ,
        ResourceLocation source,
        boolean perfect
) {
    /**
     * Validating constructor: never allow NaN/infinite direction (would poison client math).
     * 校验构造：方向禁止 NaN/无穷（会污染客户端数学）。
     */
    public StuntSignal {
        if (kind == null || phase == null) {
            throw new IllegalArgumentException("kind/phase must not be null");
        }
        if (source == null) {
            source = ResourceLocation.fromNamespaceAndPath("evasionstuntcore", "unknown");
        }
        durationTicks = Math.max(0, durationTicks);
        if (!Float.isFinite(dirX) || !Float.isFinite(dirY) || !Float.isFinite(dirZ)) {
            dirX = 0.0F;
            dirY = 0.0F;
            dirZ = 0.0F;
        }
    }

    /** True when a direction was supplied. / 是否携带方向。 */
    public boolean hasDirection() {
        return dirX != 0.0F || dirY != 0.0F || dirZ != 0.0F;
    }

    /** Copy with another phase (keeps everything else). / 复制并替换相位。 */
    public StuntSignal withPhase(StuntPhase newPhase) {
        return new StuntSignal(entityId, kind, newPhase, startTick, durationTicks, dirX, dirY, dirZ, source, perfect);
    }

    /** Copy with a different duration. / 复制并替换时长。 */
    public StuntSignal withDuration(int newDuration) {
        return new StuntSignal(entityId, kind, phase, startTick, newDuration, dirX, dirY, dirZ, source, perfect);
    }
}
