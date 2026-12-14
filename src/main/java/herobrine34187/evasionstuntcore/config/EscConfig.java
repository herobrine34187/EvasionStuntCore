package herobrine34187.evasionstuntcore.config;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * TOML config. Gameplay numbers live in the consuming mod (P2); this lib only owns switches/limits.
 * TOML 配置。玩法数值属于调用方（P2），本库只持有开关与上限。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public final class EscConfig {
    public static final ModConfigSpec COMMON_SPEC;
    public static final Common COMMON;
    public static final ModConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;

    static {
        Pair<Common, ModConfigSpec> common = new ModConfigSpec.Builder().configure(Common::new);
        COMMON = common.getLeft();
        COMMON_SPEC = common.getRight();

        Pair<Client, ModConfigSpec> client = new ModConfigSpec.Builder().configure(Client::new);
        CLIENT = client.getLeft();
        CLIENT_SPEC = client.getRight();
    }

    private EscConfig() {
    }

    /** Server/client-agnostic switches. / 服务端通用开关。 */
    public static final class Common {
        public final ModConfigSpec.BooleanValue signalsEnabled;
        public final ModConfigSpec.BooleanValue invulnerabilityEnabled;
        public final ModConfigSpec.ConfigValue<String> invulnerabilityBypassTags;
        public final ModConfigSpec.IntValue invulnerabilityMaxTicks;
        public final ModConfigSpec.BooleanValue effectsEnabled;
        public final ModConfigSpec.IntValue afterimageMaxInstances;
        public final ModConfigSpec.IntValue afterimageQuality;
        public final ModConfigSpec.DoubleValue afterimageMinDistance;
        public final ModConfigSpec.IntValue broadcastRadius;
        // Added 2026-12-11: global switch for the breakwind sound (specs keep working otherwise).
        // 2026-12-11 新增：破风音效的全局开关（其余表现照常）。
        public final ModConfigSpec.BooleanValue breakwindSound;
        public final ModConfigSpec.BooleanValue allowClientReport;
        // Added 2026-12-11: report other mods' damage cancellations as a public event.
        // 2026-12-11 新增：把其它模组的伤害取消作为公开事件报告。
        public final ModConfigSpec.BooleanValue eventsReportCancelledDamage;

        Common(ModConfigSpec.Builder b) {
            b.push("signals");
            signalsEnabled = b.comment("Master switch for stunt signal dispatch.")
                    .comment("特技信号分发总开关。")
                    .define("enabled", true);
            b.pop();

            b.push("invulnerability");
            invulnerabilityEnabled = b.comment("Master switch for the invulnerability mechanism.")
                    .comment("无敌帧机制总开关。")
                    .define("enabled", true);
            invulnerabilityBypassTags = b.comment("Comma separated damage type tags that ignore invulnerability.",
                            "Example: minecraft:bypasses_invulnerability")
                    .comment("忽略无敌的伤害类型标签，逗号分隔。")
                    .define("bypass_tags", "minecraft:bypasses_invulnerability");
            invulnerabilityMaxTicks = b.comment("Safety valve: cap for a single grant (ticks).")
                    .comment("安全阀：单次授予的最大刻数。")
                    .defineInRange("max_ticks", 200, 1, 72000);
            b.pop();

            b.push("effects");
            effectsEnabled = b.comment("Master switch for visual effects.")
                    .comment("特效总开关。")
                    .define("enabled", true);
            afterimageMaxInstances = b.comment("Hard cap of concurrent afterimage ghosts (performance).")
                    .comment("同时存在的残影实例上限（性能）。")
                    .defineInRange("afterimage_max_instances", 32, 0, 512);
            afterimageQuality = b.comment("0 = off, 1 = position+yaw, 2 = include limb pose.")
                    .comment("0=关，1=位置+朝向，2=含四肢姿态。")
                    .defineInRange("afterimage_quality", 2, 0, 2);
            // Ghosts closer than this to the camera are not drawn, so the trail never blocks the
            // first-person view (applies to every observer, including other players).
            // 距离相机小于该值的残影不绘制，避免第一人称被糊住（对所有观察者生效，含其他玩家）。
            // Added 2026-12-09 / 2026-12-09 新增。
            afterimageMinDistance = b.comment("Do not draw afterimage ghosts closer than this many blocks to the camera (0 disables).")
                    .comment("残影与相机距离小于该值（格）时不绘制；0 表示关闭此裁剪。")
                    .defineInRange("afterimage_min_distance", 0.5D, 0.0D, 16.0D);
            broadcastRadius = b.comment("Radius (blocks) for breakwind particle broadcast. Sound range comes from the",
                            "sound event's own volume rule (16 blocks, or 16 x volume above 1.0).")
                    .comment("破风粒子的广播半径（方块）。音效范围由音效自带的音量规则决定（16 格，音量 >1 时为 16×volume）。")
                    .defineInRange("broadcast_radius", 48, 1, 256);
            // Added 2026-12-11: mute all breakwind sounds while keeping particles and rings.
            // 2026-12-11 新增：静音所有破风音效，同时保留粒子与环。
            breakwindSound = b.comment(
                            "Play the breakwind sound layer. Turning this off keeps particles, rings and",
                            "screen effects; each spec can still silence its own sound with \"sound\": \"none\".")
                    .comment("是否播放破风音效层。关掉后粒子、环、屏幕特效照常；",
                            "单个规格仍可用 \"sound\": \"none\" 自行静音。")
                    .define("breakwind_sound", true);
            b.pop();

            b.push("security");
            allowClientReport = b.comment("Allow client-side stunt reports. Keep false for server authority.")
                    .comment("是否允许客户端上报特技事实。服务端权威请保持 false。")
                    .define("allow_client_report", false);
            b.pop();

            // Added 2026-12-11: notification about damage that someone else cancelled.
            // 2026-12-11 新增：关于"别人取消了这次伤害"的通知开关。
            b.push("events");
            eventsReportCancelledDamage = b.comment(
                            "Post IncomingDamageCancelledEvent (and the script event StuntEvents.avoided) when an",
                            "incoming damage event was cancelled, so integrations can recognise a dodged hit.",
                            "The library's own invulnerability cancellations are reported with byEvasionStuntCore = true.")
                    .comment("当一次来袭伤害被取消时，是否派发 IncomingDamageCancelledEvent（以及脚本事件 StuntEvents.avoided），",
                            "供接入方识别「这一下被躲开了」。本库自己无敌帧造成的取消会带 byEvasionStuntCore = true。")
                    .define("report_cancelled_damage", true);
            b.pop();
        }
    }

    /** Client-only switches. / 仅客户端开关。 */
    public static final class Client {
        public final ModConfigSpec.BooleanValue clientEffectsEnabled;

        Client(ModConfigSpec.Builder b) {
            b.push("effects");
            clientEffectsEnabled = b.comment("Render effects on this client (visual opt-out).")
                    .comment("本客户端是否渲染特效（视觉开关）。")
                    .define("enabled", true);
            b.pop();
        }
    }

    /** Parsed bypass tag list (lower-cased, trimmed). / 解析后的 bypass 标签列表。 */
    public static List<String> bypassTagList() {
        String raw = COMMON.invulnerabilityBypassTags.get();
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
