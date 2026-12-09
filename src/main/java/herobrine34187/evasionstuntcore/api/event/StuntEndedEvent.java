package herobrine34187.evasionstuntcore.api.event;

import herobrine34187.evasionstuntcore.api.StuntSignal;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;

/**
 * Fired when a started stunt reaches its end tick (or its owner disappears).
 * 当已开始的特技到达结束刻（或其持有者消失）时触发。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public class StuntEndedEvent extends Event {
    private final ServerLevel level;
    private final StuntSignal signal;

    public StuntEndedEvent(ServerLevel level, StuntSignal signal) {
        this.level = level;
        this.signal = signal;
    }

    public ServerLevel getLevel() {
        return level;
    }

    public StuntSignal getSignal() {
        return signal;
    }
}
