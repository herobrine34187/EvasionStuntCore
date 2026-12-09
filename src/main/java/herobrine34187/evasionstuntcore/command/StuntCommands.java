package herobrine34187.evasionstuntcore.command;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.InvulnerabilityApi;
import herobrine34187.evasionstuntcore.api.StuntApi;
import herobrine34187.evasionstuntcore.api.StuntKind;
import herobrine34187.evasionstuntcore.api.StuntPhase;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import herobrine34187.evasionstuntcore.core.ScriptHooks;
import herobrine34187.evasionstuntcore.effect.EffectRegistry;
import herobrine34187.evasionstuntcore.effect.EffectSpec;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Debug command set: {@code /evasionstuntcore emit|emitAt|grant|invuln|listEffects|reload|sources}.
 * 调试命令集：{@code /evasionstuntcore emit|emitAt|grant|invuln|listEffects|reload|sources}。
 *
 * <p>Created 2026-12-09; {@code emitAt} and the optional {@code phase} argument added 2026-12-09
 * so every default spec (including {@code parry/success}) can be triggered from chat or console.
 * <p>2026-12-09 创建；{@code emitAt} 与可选 {@code phase} 参数于 2026-12-09 新增，
 * 这样每条默认规格（含 {@code parry/success}）都能从聊天栏或控制台触发。
 */
public final class StuntCommands {
    private StuntCommands() {
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("evasionstuntcore")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("emit")
                        .then(Commands.argument("kind", StringArgumentType.word())
                                .executes(ctx -> emitSignal(ctx, null, 10, "start"))
                                .then(Commands.argument("durationTicks", IntegerArgumentType.integer(0, 200))
                                        .executes(ctx -> emitSignal(ctx, null, intOf(ctx, "durationTicks"), "start"))
                                        .then(Commands.argument("phase", StringArgumentType.word())
                                                .executes(ctx -> emitSignal(ctx, null,
                                                        intOf(ctx, "durationTicks"), str(ctx, "phase")))))))
                // Works for any entity (mobs, and later P3 maids), so the FX path can be tested
                // from the server console without a player being online.
                // 对任意实体生效（怪物，以及将来的 P3 女仆），因此无需玩家在线也能从服务端控制台测试特效路径。
                // Added 2026-12-09 / 2026-12-09 新增。
                .then(Commands.literal("emitAt")
                        .then(Commands.argument("targets", EntityArgument.entities())
                                .then(Commands.argument("kind", StringArgumentType.word())
                                        .executes(ctx -> emitSignal(ctx, EntityArgument.getEntities(ctx, "targets"), 10, "start"))
                                        .then(Commands.argument("durationTicks", IntegerArgumentType.integer(0, 200))
                                                .executes(ctx -> emitSignal(ctx,
                                                        EntityArgument.getEntities(ctx, "targets"),
                                                        intOf(ctx, "durationTicks"), "start"))
                                                .then(Commands.argument("phase", StringArgumentType.word())
                                                        .executes(ctx -> emitSignal(ctx,
                                                                EntityArgument.getEntities(ctx, "targets"),
                                                                intOf(ctx, "durationTicks"), str(ctx, "phase"))))))))
                .then(Commands.literal("grant")
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 200))
                                .executes(ctx -> grant(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "ticks")))))
                .then(Commands.literal("invuln")
                        .executes(ctx -> invuln(ctx.getSource())))
                .then(Commands.literal("listEffects")
                        .executes(ctx -> listEffects(ctx.getSource())))
                .then(Commands.literal("reload")
                        .executes(ctx -> reload(ctx.getSource())))
                .then(Commands.literal("sources")
                        .executes(ctx -> sources(ctx.getSource()))));
    }

    private static String str(CommandContext<CommandSourceStack> ctx, String name) {
        return StringArgumentType.getString(ctx, name);
    }

    private static int intOf(CommandContext<CommandSourceStack> ctx, String name) {
        return IntegerArgumentType.getInteger(ctx, name);
    }

    /**
     * Emits one signal for one player (targets == null) or for every selected entity.
     * 为单个玩家（targets == null）或每个选中实体上报一次信号。
     *
     * <p>Direction is each entity's look vector; {@code perfect} is set for SUCCESS so the default
     * parry-success spec behaves like a real parry.
     * 方向取各实体视线；SUCCESS 会把 {@code perfect} 设为真，使默认弹反成功规格与真实弹反一致。
     */
    private static int emitSignal(CommandContext<CommandSourceStack> ctx, Collection<? extends Entity> targets,
                                  int durationTicks, String phaseName) {
        CommandSourceStack source = ctx.getSource();
        StuntKind kind = StuntKind.byName(str(ctx, "kind"));
        if (kind == null) {
            source.sendFailure(Component.literal("Unknown kind: " + str(ctx, "kind") + " (roll/dodge/parry)"));
            return 0;
        }
        StuntPhase phase;
        try {
            phase = StuntPhase.valueOf(phaseName.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            source.sendFailure(Component.literal("Unknown phase: " + phaseName + " (start/success/end)"));
            return 0;
        }

        List<? extends Entity> entities;
        if (targets != null) {
            entities = List.copyOf(targets);
        } else {
            try {
                entities = List.of(source.getPlayerOrException());
            } catch (CommandSyntaxException ex) {
                source.sendFailure(Component.literal("emit needs a player; use emitAt <targets> ... instead"));
                return 0;
            }
        }

        int effectiveDuration = phase == StuntPhase.START ? durationTicks : 0;
        int emitted = 0;
        for (Entity entity : entities) {
            if (!(entity.level() instanceof ServerLevel level)) {
                continue;
            }
            Vec3 dir = entity.getLookAngle();
            StuntSignal signal = new StuntSignal(
                    entity.getId(), kind, phase, level.getGameTime(), effectiveDuration,
                    (float) dir.x, (float) dir.y, (float) dir.z,
                    EvasionStuntCore.rl("command"), phase == StuntPhase.SUCCESS);
            if (StuntApi.emit(level, signal)) {
                emitted++;
            }
        }

        int ok = emitted;
        source.sendSuccess(() -> Component.literal("Emitted " + kind + "/" + phase + " for " + ok + "/"
                + entities.size() + " entities" + (phase == StuntPhase.START ? " (" + effectiveDuration + " ticks)" : "")), false);
        return ok;
    }

    private static int grant(CommandSourceStack source, int ticks) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            boolean ok = InvulnerabilityApi.grant(player, ticks, EvasionStuntCore.rl("command"));
            source.sendSuccess(() -> Component.literal(ok
                    ? "Granted invulnerability for " + ticks + " ticks"
                    : "Invulnerability disabled by config"), false);
            return ok ? 1 : 0;
        } catch (Exception ex) {
            source.sendFailure(Component.literal("grant failed: " + ex.getMessage()));
            return 0;
        }
    }

    private static int invuln(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            int left = InvulnerabilityApi.remainingTicks(player);
            source.sendSuccess(() -> Component.literal("Invulnerable: " + InvulnerabilityApi.isInvulnerable(player)
                    + ", remaining=" + left + " ticks"), false);
            return 1;
        } catch (Exception ex) {
            source.sendFailure(Component.literal("invuln failed: " + ex.getMessage()));
            return 0;
        }
    }

    private static int listEffects(CommandSourceStack source) {
        var specs = EffectRegistry.specs();
        source.sendSuccess(() -> Component.literal("Loaded effect specs: " + specs.size()), false);
        for (EffectSpec spec : specs) {
            source.sendSuccess(() -> Component.literal(" - " + spec.id() + " [" + spec.kind() + "/" + spec.phase()
                    + " src=" + spec.source() + " prio=" + spec.priority() + " layers=" + spec.layers().size() + "]"), false);
        }
        return specs.size();
    }

    private static int reload(CommandSourceStack source) {
        try {
            int count = EffectRegistry.reloadNow(source.getServer().getResourceManager());
            source.sendSuccess(() -> Component.literal("Reloaded " + count + " effect spec(s)"), false);
            return count;
        } catch (Exception ex) {
            source.sendFailure(Component.literal("reload failed: " + ex.getMessage()));
            return 0;
        }
    }

    private static int sources(CommandSourceStack source) {
        Set<String> distinct = new LinkedHashSet<>();
        for (EffectSpec spec : EffectRegistry.specs()) {
            distinct.add(spec.source());
        }
        source.sendSuccess(() -> Component.literal("Effect sources: " + String.join(", ", distinct)), false);
        // Reflects the real hook state instead of a stale "skeleton" string.
        // 反映真实钩子状态，而不是过时的 "skeleton" 文案。
        // Changed 2026-12-09 / 2026-12-09 变更。
        source.sendSuccess(() -> Component.literal("KubeJS integration: "
                + (ScriptHooks.hasHook() ? "enabled (StuntEvents + StuntCore)" : "not installed")), false);
        return distinct.size();
    }
}
