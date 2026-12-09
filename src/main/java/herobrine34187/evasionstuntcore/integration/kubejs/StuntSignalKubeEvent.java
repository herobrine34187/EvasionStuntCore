package herobrine34187.evasionstuntcore.integration.kubejs;

import java.util.Locale;

import dev.latvian.mods.kubejs.event.KubeEvent;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * KubeJS view of a stunt signal. Getters become script properties ({@code event.entity}, {@code event.kind}, ...).
 * 特技信号在 KubeJS 中的视图。getter 会变成脚本属性（{@code event.entity}、{@code event.kind} 等）。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public class StuntSignalKubeEvent implements KubeEvent {
    private final ServerLevel level;
    private final StuntSignal signal;

    public StuntSignalKubeEvent(ServerLevel level, StuntSignal signal) {
        this.level = level;
        this.signal = signal;
    }

    /** Raw signal, for mods that want the record instead of the flattened getters. / 原始信号记录。 */
    public StuntSignal getSignal() {
        return signal;
    }

    /** The subject entity (may be null if it already left the level). / 主体实体（可能已离开世界而为 null）。 */
    public Entity getEntity() {
        return level.getEntity(signal.entityId());
    }

    public int getEntityId() {
        return signal.entityId();
    }

    /** Lower-case kind: {@code roll} / {@code dodge} / {@code parry}. / 小写种类：roll / dodge / parry。 */
    public String getKind() {
        return signal.kind().name().toLowerCase(Locale.ROOT);
    }

    /** Lower-case phase: {@code start} / {@code success} / {@code end}. / 小写相位。 */
    public String getPhase() {
        return signal.phase().name().toLowerCase(Locale.ROOT);
    }

    public int getDuration() {
        return signal.durationTicks();
    }

    public long getStartTick() {
        return signal.startTick();
    }

    /** Reporting mod id, e.g. {@code evasionandparrystunt}. / 上报者 id。 */
    public String getSource() {
        return signal.source().toString();
    }

    public boolean isPerfect() {
        return signal.perfect();
    }

    /** Direction as [x, y, z]; zeros when no direction was supplied. / 方向数组 [x,y,z]，无方向时为全零。 */
    public double[] getDirection() {
        return new double[]{signal.dirX(), signal.dirY(), signal.dirZ()};
    }
}
