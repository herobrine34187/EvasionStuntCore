package herobrine34187.evasionstuntcore.api.event;

import herobrine34187.evasionstuntcore.api.StuntSignal;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * Fired on the NeoForge bus right before a signal is broadcast / turned into FX.
 * 在信号广播/转成特效之前，于 NeoForge 事件总线触发。
 *
 * <p>P2 listens to this for {@code kind == PARRY && phase == START} to open its parry window.
 * <p>P2 监听 {@code kind==PARRY && phase==START} 来开启弹反窗口。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public class StuntSignalEvent extends Event implements ICancellableEvent {
    private final ServerLevel level;
    private final StuntSignal signal;

    public StuntSignalEvent(ServerLevel level, StuntSignal signal) {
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
