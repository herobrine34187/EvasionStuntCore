package herobrine34187.evasionstuntcore.integration.kubejs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.InvulnerabilityApi;
import herobrine34187.evasionstuntcore.api.StuntApi;
import herobrine34187.evasionstuntcore.api.StuntKind;
import herobrine34187.evasionstuntcore.effect.EffectRegistry;
import herobrine34187.evasionstuntcore.effect.EffectSpec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Script binding exposed as the global {@code StuntCore}: scripts can report stunts without Java.
 * 以全局名 {@code StuntCore} 暴露给脚本：脚本无需 Java 即可上报特技。
 *
 * <p>Only registered in the SERVER script scope, because every method needs a {@link ServerLevel}.
 * 只在 SERVER 脚本作用域注册，因为所有方法都需要 {@link ServerLevel}。
 *
 * <p>Entities are accepted as {@code Entity} (players, and also mobs / maid entities), matching the
 * Java API. Client-only entities are rejected with {@code false}.
 * 实体参数是 {@code Entity}（玩家，也可以是怪物/女仆），与 Java API 一致；纯客户端实体会返回 {@code false}。
 *
 * <p>Usage / 用法:
 * {@code StuntCore.emit(player, 'roll', 10)} / {@code StuntCore.emitDir(player, 'dodge', 8, dx, dy, dz)}
 *
 * <p>Created 2026-12-09; parameters widened from ServerPlayer to Entity 2026-12-09.
 * <p>2026-12-09 创建；2026-12-09 形参由 ServerPlayer 放宽为 Entity。
 */
public final class StuntKubeBindings {
    public static final StuntKubeBindings INSTANCE = new StuntKubeBindings();

    private StuntKubeBindings() {
    }

    /** Report a START signal (look direction is used as the direction). / 上报 START 信号（用视线方向作为方向）。 */
    public boolean emit(Entity entity, String kindName, int durationTicks) {
        StuntKind kind = parseKind(kindName);
        if (entity == null || kind == null || !(entity.level() instanceof ServerLevel level)) {
            return false;
        }
        return StuntApi.emitStart(level, entity, kind, durationTicks, entity.getLookAngle(),
                EvasionStuntCore.rl("kubejs"));
    }

    /**
     * Report a START signal with an explicit direction (e.g. a dash vector from another mod).
     * 用显式方向上报 START 信号（例如别的模组给出的冲刺向量）。
     *
     * <p>Added 2026-12-09: scripts that integrate dash/dodge mods need the movement direction,
     * not the look direction, so the breakwind ring faces the dash.
     * <p>2026-12-09 新增：联动冲刺/闪避模组的脚本需要"移动方向"而不是视线，破风环才会朝冲刺方向。
     */
    public boolean emitDir(Entity entity, String kindName, int durationTicks,
                           double dirX, double dirY, double dirZ) {
        StuntKind kind = parseKind(kindName);
        if (entity == null || kind == null || !(entity.level() instanceof ServerLevel level)) {
            return false;
        }
        return StuntApi.emitStart(level, entity, kind, durationTicks, new Vec3(dirX, dirY, dirZ),
                EvasionStuntCore.rl("kubejs"));
    }

    /** Report a SUCCESS signal (perfect dodge / successful parry). / 上报 SUCCESS 信号（完美闪避/弹反成功）。 */
    public boolean emitSuccess(Entity entity, String kindName) {
        return emitSuccess(entity, kindName, 0);
    }

    /**
     * SUCCESS with an afterimage sampling window (0 = a single frozen ghost).
     * 带残影采样窗口的 SUCCESS（0 = 一个定格残影）。
     *
     * <p>Handy for "perfect dodge should leave a trail": the window only affects client trails.
     * 适合"完美闪避要拖残影"：窗口只影响客户端轨迹。
     *
     * <p>Added 2026-12-11.
     * <p>2026-12-11 新增。
     */
    public boolean emitSuccess(Entity entity, String kindName, int durationTicks) {
        StuntKind kind = parseKind(kindName);
        if (entity == null || kind == null || !(entity.level() instanceof ServerLevel level)) {
            return false;
        }
        return StuntApi.emitSuccess(level, entity, kind, durationTicks, EvasionStuntCore.rl("kubejs"));
    }

    /** Report an END signal. / 上报 END 信号。 */
    public boolean emitEnd(Entity entity, String kindName) {
        StuntKind kind = parseKind(kindName);
        if (entity == null || kind == null || !(entity.level() instanceof ServerLevel level)) {
            return false;
        }
        return StuntApi.emitEnd(level, entity, kind, EvasionStuntCore.rl("kubejs"));
    }

    /** Grant invulnerability from a script. / 脚本授予无敌。 */
    public boolean grantInvuln(Entity entity, int ticks) {
        if (entity == null || !(entity.level() instanceof ServerLevel)) {
            return false;
        }
        return InvulnerabilityApi.grant(entity, ticks, EvasionStuntCore.rl("kubejs"));
    }

    /** Remaining invulnerability ticks. / 剩余无敌刻数。 */
    public int remainingInvuln(Entity entity) {
        return entity == null ? 0 : InvulnerabilityApi.remainingTicks(entity);
    }

    /** Loaded effect spec ids (debug helper). / 已加载的特效规格 id（调试用）。 */
    public List<String> listEffects() {
        List<String> ids = new ArrayList<>();
        for (EffectSpec spec : EffectRegistry.specs()) {
            ids.add(spec.id().toString());
        }
        return ids;
    }

    private static StuntKind parseKind(String kindName) {
        if (kindName == null) {
            return null;
        }
        StuntKind kind = StuntKind.byName(kindName);
        if (kind == null) {
            EvasionStuntCore.LOG.warn("[EvasionStuntCore] script passed unknown kind '{}' (expected roll/dodge/parry)",
                    kindName.toLowerCase(Locale.ROOT));
        }
        return kind;
    }
}
