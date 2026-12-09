package herobrine34187.evasionstuntcore.core;

import net.minecraft.resources.ResourceLocation;

/**
 * Per-entity invulnerability window holder (server side, not serialized).
 * 每实体的无敌窗口容器（服务端，不序列化）。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public final class InvulnData {
    private long endTick = Long.MIN_VALUE;
    private ResourceLocation source = null;

    /** True when {@code now < endTick}. / 当 now 早于结束刻时为真。 */
    public boolean activeAt(long now) {
        return now < endTick;
    }

    public int remainingAt(long now) {
        long left = endTick - now;
        if (left <= 0) {
            return 0;
        }
        return left > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) left;
    }

    /**
     * Extend the window; keeps the later end tick (grants never shorten).
     * 延长窗口；只接受更晚的结束刻（授予不会缩短已有无敌）。
     */
    public void extendTo(long newEndTick, ResourceLocation newSource) {
        if (newEndTick > endTick) {
            endTick = newEndTick;
            source = newSource;
        }
    }

    public void clear() {
        endTick = Long.MIN_VALUE;
        source = null;
    }

    public long endTick() {
        return endTick;
    }

    public ResourceLocation source() {
        return source;
    }
}
