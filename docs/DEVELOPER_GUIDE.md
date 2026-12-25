# Evasion Stunt Core · 开发者指南

本文面向上手本库的**模组开发者**与**KubeJS 脚本作者**。内容只依赖本仓库内的代码与资源：
包名、类名、数据包路径、配置键、命令与协议版本都是当前源码的事实。

- 目标环境：Minecraft **1.21.1** / NeoForge **21.1.248+** / Java **21**
- 版本：`0.1.0`（许可证 MIT）
- 可选依赖：KubeJS `2101.7.2+`（只有脚本桥需要）

> 如果你只想"看效果"：装好 jar，用 `/evasionstuntcore emit roll`（破风 + 环 + FOV）与
> `/evasionstuntcore emit dodge`（再加残影）即可。
> 想改手感：写数据包 JSON，不用改 Java。

---

## 1. 设计边界

本库是**库模组**，只做四件事，且四件事互相独立：

| 能力 | 入口 | 端点 |
|---|---|---|
| 抽象信号 | `StuntApi` / `StuntSignalEvent` | 服务端发起，广播到客户端 |
| 无敌帧 | `InvulnerabilityApi` | 仅服务端 |
| 数据驱动特效 | `data/<ns>/effects/*.json` | 服务端解析 + 客户端渲染 |
| 脚本桥（可选） | KubeJS `StuntEvents` / `StuntCore` | 服务端脚本 |

**不属于本库**：什么时候该闪避、窗口长度、冷却、位移曲线、按键、耐久、体力、反制效果、UI。
这些由调用方决定；本库只在你调用时执行机制。

**依赖方向（硬约束）**：`api` 包不得 import `effect` / `client` / `integration`。
新增功能时若破坏这条，请先确认这是有意的（api 需要保持"可被任何模组单独编译"）。

---

## 2. 构建与环境

```bash
./gradlew build          # 产物 build/libs/evasionstuntcore-<version>.jar
./gradlew runServer      # 开发用服务端（配置与日志在 run/）
./gradlew runClient      # 开发用客户端
./gradlew compileJava    # 最快的一次语法检查
```

- 构建使用 ModDevGradle，首次运行会反编译 Minecraft（较慢），之后是增量。
- `libs/` 下的 **KubeJS / Rhino jar 只用于编译期**（`build.gradle` 里是 `compileOnly fileTree(...)`）：
  它们不会被打进产物，也不会成为运行时硬依赖。仓库里不应提交这些第三方 jar。
- 没有 KubeJS 时，`integration/kubejs` 下的类**根本不会被加载**（`kubejs.plugins.txt` 无人读取），
  信号 / 无敌帧 / 特效照常工作。
- `examples/` 里有可直接用的示例：
  `examples/kubejs/server_scripts/evasion_stunt.js`（脚本：监听 + 主动上报）与
  `examples/datapack/esctest/`（数据包：世界加载时给一只僵尸发信号，**没有玩家也能验证服务端链路**，
  用法见 §14 的排查思路）。示例默认不生效，需要自己复制到 `kubejs/` 或 `world/datapacks/`。
- hdam 翻滚桥接示例（起手环 + 完美闪避残影 + 收势环）：
  `examples/kubejs/server_scripts/hdam_roll.js` + `examples/datapack/hdam/`，说明见 §9.8。
  <!-- Added 2026-12-11 / 2026-12-11 新增 -->

---

## 3. 代码结构

```
src/main/java/herobrine34187/evasionstuntcore/
├── EvasionStuntCore.java        模组入口：注册附件、配置、网络包、事件监听、客户端初始化
├── api/                         ★ 对外契约
│   ├── StuntKind.java           ROLL / DODGE / PARRY
│   ├── StuntPhase.java          START / SUCCESS / END
│   ├── StuntSignal.java         不可变信号 record（带校验）
│   ├── StuntApi.java            emit / emitStart / emitSuccess / emitEnd
│   ├── InvulnerabilityApi.java  grant / revoke / isInvulnerable / remainingTicks
│   └── event/
│       ├── StuntSignalEvent.java  可取消，信号下发前触发
│       └── StuntEndedEvent.java   不可取消，到期或显式 END 时触发
├── core/                        ★ 服务端机制
│   ├── SignalDispatcher.java    去重 → Java 事件 → 脚本否决 → 特效 → 到期调度
│   ├── InvulnerabilityManager.java  取消 LivingIncomingDamageEvent + bypass 标签
│   ├── InvulnData.java          每实体无敌窗口（不序列化）
│   └── ScriptHooks.java         脚本引擎解耦钩子（无脚本时是空实现）
├── effect/                      ★ 服务端特效层
│   ├── EffectRegistry.java      扫描所有命名空间的 effects/*.json、解析、按优先级匹配
│   ├── EffectSpec.java          一条规格（kind/phase/source/priority/layers）
│   ├── EffectLayer.java         一层（type + 原始 JSON 参数）
│   ├── EffectService.java       信号 → 命中规格 → 破风/环 → 下发指令
│   ├── EffectBroadcast.java     破风粒子/音效（服务端执行）+ 环参数解析
│   └── FxDirective.java         下发给客户端的参数集合
├── network/
│   ├── StuntFxPayload.java      S2C 包（信号 + FxDirective）
│   └── ModPayloads.java         注册 + 发送给"追踪该实体的玩家 + 本人"
├── client/                      ★ 仅客户端（服务端不加载）
│   ├── ClientSetup.java         注册客户端监听
│   ├── ClientFxBridge.java      包入口，分发到三个渲染器
│   ├── AfterimageRenderer.java  残影：姿态采样 + 半透明玩家模型重绘
│   ├── WindRingRenderer.java    破风空气环：无贴图的 POSITION_COLOR 四边形
│   └── ScreenFxController.java  FOV 冲击 + 暗角
├── integration/kubejs/          ★ 可选脚本桥
│   ├── EvasionStuntCoreKubePlugin.java  插件入口（被 kubejs.plugins.txt 发现）
│   ├── StuntKubeEvents.java             事件组 StuntEvents
│   ├── StuntSignalKubeEvent.java        事件对象（getter 即脚本属性）
│   └── StuntKubeBindings.java           全局绑定 StuntCore
├── command/StuntCommands.java   调试命令
└── registry/ModAttachments.java attachment 类型注册

src/main/resources/
├── kubejs.plugins.txt
└── data/evasionstuntcore/effects/{roll_default,dodge_default,parry_guard,parry_default}.json
```

---

## 4. 概念模型

```java
public enum StuntKind  { ROLL, DODGE, PARRY }        // 没有 GUARD
public enum StuntPhase { START, SUCCESS, END }

public record StuntSignal(
    int entityId,          // 任意实体（玩家 / 怪物 / 女仆……）
    StuntKind kind,
    StuntPhase phase,
    long startTick,        // 服务端 gameTime
    int durationTicks,     // START：END 时刻 + 残影采样窗口；SUCCESS：仅残影采样窗口
    float dirX, dirY, dirZ,// 方向；0,0,0 表示"无方向"
    ResourceLocation source,   // 上报者标识
    boolean perfect        // SUCCESS 一般为 true
) {}
```

构造器会做兜底：`durationTicks` 夹到 ≥0；方向出现 NaN/Inf 时置零；`source` 为 null 时用
`evasionstuntcore:unknown`。**方向不会自动归一化**，库只把它当作"朝向"使用。
`0,0,0` 的语义：破风环会退回实体视线方向（环面对称，朝前朝后画出来一样）。

---

## 5. 信号流程（改行为前务必按这个顺序理解）

```
StuntApi.emit(...)
  └─ SignalDispatcher.emit(level, signal)
       1. signals.enabled == false        → 直接返回 false（不抛事件、不播特效）
       2. 同一 (entityId, kind, phase) 在同一 gameTime 重复 → 返回 true，静默丢弃
       3. post StuntSignalEvent（可取消） → 被取消则返回 false
       4. ScriptHooks.fire(...)（KubeJS） → 脚本 cancel 则返回 false（只压制特效）
       5. EffectService.onSignal(...)：命中规格 → 破风/环 → S2C_StuntFx
       6. START：登记到期时刻（startTick + durationTicks）；END：移除登记
SignalDispatcher.onServerTick（每 tick）
       到期条目 → post StuntEndedEvent + 脚本 StuntEvents.ended
```

要点：

- **去重键不包含 source**：同 tick 里两个不同模组上报同一 `(实体, kind, phase)`，只有第一个生效。
- **Java 事件先于脚本**：脚本的 `event.cancel()` 拦不住已经分发给 Java 监听器的事件（例如玩法模组的窗口开启）。
- **END 有两个来源**：显式 `emitEnd`（走完整流程，会命中 `END` 规格，因此可以画环/屏幕层）与到期
  （只发事件，**不再命中特效规格**——到期后的 `END` 规格不会播放）。想在动作结束时播特效，必须显式发 END。
  <!-- Changed 2026-12-11: explicit END now renders END layers on the client / 2026-12-11 变更：显式 END 现在会在客户端绘制 END 层 -->

---

## 6. Java API

### 6.1 上报信号 · `StuntApi`

```java
ServerLevel level = (ServerLevel) player.level();
ResourceLocation src = ResourceLocation.parse("mymod:roll");

StuntApi.emitStart(level, player, StuntKind.ROLL, 10, player.getLookAngle(), src);
StuntApi.emitSuccess(level, player, StuntKind.PARRY, src);
StuntApi.emitEnd(level, player, StuntKind.ROLL, src);

// 完全自定义
StuntApi.emit(level, new StuntSignal(player.getId(), StuntKind.DODGE, StuntPhase.START,
        level.getGameTime(), 8, dx, dy, dz, src, false));
```

- **仅服务端**：传入客户端 `Level` 会抛 `IllegalStateException`（刻意不做静默失败）。
- 返回 `false` 表示"被开关关掉 / 被事件取消 / 被脚本否决"。
- `emitStart` 的方向取你传的 `Vec3`；`emitSuccess` / `emitEnd` 方向为 0、`perfect` 由 `emitSuccess` 置 true。
- `emitSuccess` 还有一个重载 `emitSuccess(level, entity, kind, durationTicks, source)`：该时长**只**作为
  客户端残影采样窗口，不会产生调度条目（调度只属于 START）。0 = 一个定格残影，N = N 次采样。
  <!-- Added 2026-12-11 / 2026-12-11 新增 -->

### 6.2 事件

```java
// 注册（在模组构造器里，或用 @EventBusSubscriber(modid = "mymod")）
NeoForge.EVENT_BUS.addListener(MyMod::onStuntSignal);

static void onStuntSignal(StuntSignalEvent event) {
    StuntSignal s = event.getSignal();
    if (s.kind() == StuntKind.PARRY && s.phase() == StuntPhase.START) {
        openParryWindow(s.entityId());   // 窗口长度由自己配，不看 s.durationTicks()
    }
}
```

| 事件 | 何时 | 可取消 | 取消后果 |
|---|---|---|---|
| `StuntSignalEvent` | 每次 `emit`（未去重时） | ✅ | 不播特效、不触发脚本；其它监听器仍会收到 |
| `StuntEndedEvent` | 到期 / 显式 END | ❌ | — |
| `IncomingDamageCancelledEvent` | 来袭伤害结束时已被某人取消（见 §6.5；受可选报告开关影响） | ❌ | — |
| `InvulnerabilityBlockedDamageEvent` | P1 无敌实际挡下来袭伤害时同步发布（见 §6.5a；始终发布） | ❌ | — |

**优先级建议**：无敌帧内部用 `EventPriority.HIGH`（先判掉）；玩法模组的伤害处理建议 `LOWEST`，
以便看到最终伤害值。优先级方向是 `HIGHEST → LOWEST`，同优先级按注册顺序（`bus 8.0.5` 的
`EventBus` 只跳过"不接收取消"的监听器，从不中断遍历，已核实）。

### 6.3 无敌帧 · `InvulnerabilityApi`

```java
InvulnerabilityApi.grant(entity, 8, src);        // 授予 8 tick；多次调用取最晚结束刻
InvulnerabilityApi.isInvulnerable(entity);       // 只反映本机制的窗口
InvulnerabilityApi.remainingTicks(entity);
InvulnerabilityApi.revoke(entity);               // 动作被打断时提前解除
```

实现与约束：

- 在 `LivingIncomingDamageEvent` 里 `setCanceled(true)`；**不使用** `Entity#invulnerableTime`
  （那是原版受击冷却，大伤害会穿透，且清零会扰乱原版无敌帧）。
- 0.2.0 起，如果事件在到达本库前已被其他权威取消，本库不再改标为自身取消；`byEvasionStuntCore` 只表示确实是 P1 挡下的伤害。
- 0.2.0 起，P1 每次实际挡下活体伤害后都会同步发布 `InvulnerabilityBlockedDamageEvent`（见 §6.5a）。
- 带 `invulnerability.bypass_tags` 标签的伤害照常生效（默认 `minecraft:bypasses_invulnerability`，
  覆盖 `/kill`、虚空等），标签列表逗号分隔，可被数据包修改。
- `invulnerability.max_ticks`（默认 200）是防脚本写错的安全阀。
- 状态存在 **attachment**（`NeoForgeRegistries.Keys.ATTACHMENT_TYPES`），**刻意不序列化**：重登不会带着旧窗口。
- 仅服务端；客户端实体调用会抛异常。

### 6.4 脚本钩子 · `ScriptHooks`（给"不想依赖 KubeJS"的集成方）

`ScriptHooks.setSignalHook((level, signal) -> boolean)`：安装一个"脚本否决"钩子，返回 `false` 表示
"别播这次特效"。KubeJS 桥就是装在这里的。核心代码不 import 任何脚本引擎类型，这是本库"可选脚本"的实现方式。

### 6.5 伤害被取消的通知 · `IncomingDamageCancelledEvent`

**仅服务端**，`NeoForge.EVENT_BUS`，**不可取消**。当一次来袭伤害被"某人"取消后触发，
触发时伤害已经被挡下（本库用 `EventPriority.LOWEST` + `receiveCanceled = true` 排在所有监听器之后）。

| 字段 | 类型 | 说明 |
|---|---|---|
| `getLevel()` | `ServerLevel` | 发生维度 |
| `getEntity()` | `LivingEntity` | 没有吃到这次伤害的实体 |
| `getSource()` | `DamageSource` | 被取消那一下的来源 |
| `getOriginalAmount()` | float | 未被任何监听器改动前的值 |
| `getAmount()` | float | 派发结束时看到的值 |
| `isByEvasionStuntCore()` | boolean | `true` = 本库的无敌帧挡的（用对象身份标记剔除，不会误报成"躲开"） |
| `getGameTick()` | long | 服务端 `gameTime` |

三条必须记住的语义：

1. **它是事实通知，不是决策点**。要"判定这次是翻滚躲掉的"，请在监听器里结合动作模组自己的状态
   （例如 hdam 的 `Dodge.isDodging`），再调 `StuntApi.emitSuccess(...)` —— 本库不替你决定 kind。
2. **"被取消" ≠ "被躲开"**。取消可能来自别的闪避模组、盾牌/创造模式规则、甚至脚本自己 `event.cancel()`
   （KubeJS 的 `EntityEvents.beforeHurt` 在 `LivingDamageEvent.Pre`，同样会走到这里）。
3. **同优先级排序风险**：如果某个模组也在 `LOWEST` 且比本库更晚注册监听器，它造成的取消会被漏报。
   开关：`events.report_cancelled_damage`（默认 `true`）。

```java
NeoForge.EVENT_BUS.addListener((IncomingDamageCancelledEvent event) -> {
    if (event.isByEvasionStuntCore()) return;              // 自己的无敌帧不算躲闪
    if (!MyModApi.isDodging(event.getEntity())) return;      // 结合动作模组的状态
    StuntApi.emitSuccess((ServerLevel) event.getLevel(), event.getEntity(), StuntKind.ROLL, MyMod.id("dodge"));
});
```
<!-- Added 2026-12-11 / 2026-12-11 新增 -->

### 6.5a 无敌实际挡下伤害的事实 · `InvulnerabilityBlockedDamageEvent`（0.2.0）

`evasionstuntcore:api.event.InvulnerabilityBlockedDamageEvent` 是**仅服务端、不可取消、始终发布**的同步事实：
P1 的 `InvulnerabilityManager` 真正通过 `setCanceled(true)` 挡下一次活体来袭伤害后，在返回伤害管线前立即 post。
它不依赖 `events.report_cancelled_damage`，也不经过 `DamageCancelObserver` 的可选报告门控；若事件已被别人取消、目标不是活体、伤害带 bypass 或不在无敌窗口，则不会发布。字段：`getLevel()`（ServerLevel）、`getEntity()`（被保护的 LivingEntity）、`getSource()`（DamageSource）、`getGameTick()`。

- 用途：动作模组在自己的无敌窗口内也需要知道“命中被挡下了”，例如翻滚判定期已是无敌，但仍要把这次命中转化为闪避。
- 它是事实，不是取消决策点；监听器不能“放行”原始伤害。若需要允许伤害穿透，应使用既有 `invulnerability.bypass_tags`，或在该伤害进入 P1 之前由更高优先级取消/改写。
- 不要把它等同于 `IncomingDamageCancelledEvent`：后者是派发末尾的综合报告，可能被关闭，也会报告其他模组的取消；本事件只表示 P1 实际挡下了这一下。监听器应快速执行，异常由监听方自行兜底，避免破坏伤害管线。

```java
NeoForge.EVENT_BUS.addListener((InvulnerabilityBlockedDamageEvent event) -> {
    // Called synchronously after P1 cancelled this hit with its own invulnerability.
    // 在 P1 用自己的无敌取消本次命中后同步调用。
    MyMod.onBlockedHit(event.getEntity(), event.getSource(), event.getGameTick());
});
```
<!-- Added 2026-12-24:19-01 for the 0.2.0 roll conversion / 2026-12-24:19-01 为 0.2.0 翻滚转化新增 -->

---

## 7. 数据包特效系统

### 7.1 位置、加载与重载

```
data/<namespace>/effects/<name>.json
```

- 扫描**所有命名空间**，因此任何模组把 JSON 放进自己的 `data/<modid>/effects/` 就会被自动读到。
- 规格 id = `<namespace>:<文件名去 .json>`，例如 `evasionstuntcore:dodge_default`。
- 加载在服务端资源重载时进行：`/reload` 即生效；`/evasionstuntcore reload` 是同步重解析（调试用）。
- 单个文件坏掉只影响它自己（记一条 WARN，其余规格照常）。

### 7.2 匹配规则

```jsonc
{
  "trigger": { "kind": "dodge", "phase": "start", "source": "*" },
  "priority": 100,
  "layers": [ /* ... */ ]
}
```

| 字段 | 说明 |
|---|---|
| `trigger.kind` | `roll` / `dodge` / `parry`（大小写不敏感） |
| `trigger.phase` | `start` / `success` / `end`（大小写不敏感） |
| `trigger.source` | `"*"` 通配，或精确等于上报者 `ResourceLocation.toString()`；脚本上报的是 `evasionstuntcore:kubejs` |
| `priority` | 越大越先；**一个信号只会命中一条规格**（取第一条匹配项） |
| `layers[].type` | 层类型（见 7.3） |
| `layers[].at` | **当前不参与判定**，仅作文档用途（一条规格已绑定单一相位） |

> 同 `priority` 并列时**没有**确定性兜底顺序。需要稳定结果就显式分层 `priority`。
> 规格里未出现的键使用层默认值；数值超出范围会被夹到合法区间。

### 7.3 层类型与参数

| 层 | 参数（默认值） | 合法范围 | 说明 |
|---|---|---|---|
| `afterimage` | `count=3`, `intervalTicks=2`, `alpha=0.55`, `color="#66CCFF"`, `fadeTicks=8` | count `0..effects.afterimage_max_instances`；interval `1..20`；alpha `0..1`；fade `1..60` | 每 `intervalTicks` 采样一次姿态，最多 `count` 个，逐个按 `fadeTicks` 淡出 |
| `breakwind` | `particle="minecraft:sweep_attack"`, `sound="minecraft:entity.player.attack.sweep"`, `volume=0.8`, `pitch=1.0`, `count=12`, `spread=0.35`, `speed=0.05` | count `0..256`；spread `0..4`；speed `0..2`；volume `0..4`；pitch `0.5..2` | 服务端执行业务：粒子 + 音效；`"sound": "none"` 可只留粒子（反之 `count: 0` 只留音效）；全局静音见 `effects.breakwind_sound` |
| `ring` | `color="#FFFFFF"`, `alpha=0.35`, `radiusStart=0.6`, `radiusEnd=2.5`, `thickness=0.3`, `segments=48`, `growTicks=6`, `fadeTicks=8` | radius `0..32`；thickness `0.01..2`；segments `3..128`；grow `1..40`；fade `1..60` | 破风空气环（见 7.5） |
| `screen` | `fovPunch=6.0`, `vignette=0.25`, `fadeTicks=6` | fov `-30..30`；vignette `0..1`；fade `1..60` | 只作用于"本人" |

颜色写法：`"#RRGGBB"` / `"RRGGBB"` / `"0xRRGGBB"`；透明度是独立参数（不要写 `#AARRGGBB`）。

**残影的采样窗口来自信号本身**：`durationTicks` 决定采几个点（`age 0..durationTicks-1`，每 `intervalTicks` 一个，
最多留 `count` 个）。所以"想要轨迹"= 给信号时长；`SUCCESS` 也能带窗口（`emitSuccess` 的重载，见 §6.1）。
只想留一个定格残影就把时长留 0。

**音效**：`sound` 必须是**已注册**的 `SoundEvent` id——原版、其它模组注册的，或本库自带的
`evasionstuntcore:roll` / `:dodge` / `:parry` / `:success`（见 §7.8，资源包可替换其音频）。
`volume` / `pitch` 会被钳制到上表范围；音效的**可听半径由 `volume` 决定**（原版 `SoundEvent#getRange`：
`volume ≤ 1` → 16 格，否则 `16 × volume`），与 `effects.broadcast_radius`（只用于粒子）无关；
想整体静音用 `effects.breakwind_sound`，想单个规格静音写 `"sound": "none"`。

**未知层类型**：忽略该层并 WARN 一次（同一类型只警告一次，不会刷屏）。

### 7.4 随 jar 提供的默认规格

| 文件 | 触发 | 层 |
|---|---|---|
| `roll_default.json` | `roll/start` | `layers: []`（2026-12-24：默认翻滚不产生开始音效、破风环或屏幕层；仅保留信号与脚本生命周期。结束音由玩法模组负责） |
| `dodge_default.json` | `dodge/start` | **afterimage**(3, 2t, 0.55, `#66CCFF`, 8) + breakwind(`evasionstuntcore:dodge`, 0.7/1.25) + ring(α0.30, 0.5→2.2, 厚0.30, 5/7) + screen(5.0/0.20/5) |
| `parry_guard.json` | `parry/start` | ring(α0.22, 0.4→1.6, 厚0.24, 4/6) + screen(3.0/0.10/4) —— 刻意没有粒子/音效（想加就自己写规格 + `breakwind` 层，`evasionstuntcore:parry` 是现成锚点） |
| `parry_default.json` | `parry/success` | breakwind(`evasionstuntcore:success`, 1.0/1.0) + ring(α0.40, 0.7→3.0, 厚0.40, 4/8) + screen(8.0/0.35/8) |

- **残影只挂在 `dodge`（闪避）**；翻滚默认不带残影。
- 破风环 + FOV 冲击三者都有；粒子/音效只在 roll / dodge / parry-success 有。

覆盖方式：同名文件放入你自己的命名空间即可（`priority` 相同时"先解析到的"生效顺序不确定，建议给更高的 `priority`）。

### 7.5 破风环（`ring`）细节

- **环面法线 = 信号方向**：翻滚/闪避传"移动方向"，弹反传"镜头朝向"；方向为 0 时退回施术者视线。
- **环心 = 施术者身体中心**（脚上方 `bbHeight/2`），生成瞬间固定，不跟随实体。
- 半径从 `radiusStart` 以 ease-out 扩到 `radiusEnd`（`growTicks` 内），然后 `fadeTicks` 内线性淡出。
- `thickness` 就是"外圆半径 − 内圆半径"（单位格）。
- 渲染方式：`RenderType.debugQuads()`（无贴图的 `POSITION_COLOR` + 普通 alpha 混合 + 不剔除），
  每帧使用私有的 `MultiBufferSource`，不干扰原版批次；同时最多 32 个环。
  因此**不需要任何贴图/shader/模型资源**。

### 7.6 谁能看到什么

| 层 | 执行方 | 接收者 |
|---|---|---|
| `breakwind` 粒子 | 服务端 | `effects.broadcast_radius`（默认 48 格）内的玩家 |
| `breakwind` 音效 | 服务端 | **由 `volume` 决定半径**（原版 `SoundEvent#getRange`：`volume ≤ 1` → 16 格，否则 `16 × volume`；钳制上限 4 → 64 格），不是 `broadcast_radius` |
| `afterimage` / `ring` | 各自客户端绘制 | `S2C_StuntFx` 的接收者 = **追踪该实体的玩家 + 本人** |
| `screen` | 客户端（仅本人） | 参数随包广播，但客户端只在 `entityId == 本地玩家` 时采用 |

<!-- Changed 2026-12-11: sound radius follows vanilla volume range, not broadcast_radius / 2026-12-11 变更：音效半径按原版音量规则，与 broadcast_radius 无关 -->

### 7.7 END 相位能画什么

- **显式 `emitEnd` 才会命中 `END` 规格**（到期自动 END 不走特效层），所以"动作结束时的收势环"必须显式发 END。
- END 包在客户端**会绘制** `ring` / `screen`（以及服务端的 `breakwind`），与 START 一致。
- END 包**不会启动残影**，也不会截断正在淡出的轨迹：轨迹按自己的 `durationTicks` + `fadeTicks` 自然消失。
  （`afterimage` 层配在 END 规格上会被忽略。）
- 例外：END 规格**一层可绘制的都没有**（没有 ring 也没有 screen）时，客户端会立即关闭该实体的轨迹，
  保持"END 收尾"的旧语义。
<!-- Added 2026-12-11 / 2026-12-11 新增 -->

### 7.8 音效 id 与资源包

本库注册了 4 个音效 id，默认**重定向**到原版音频（jar 里不含任何 ogg）：

| id | 默认音源 | 谁在用 |
|---|---|---|
| `evasionstuntcore:roll` | `minecraft:entity.player.attack.sweep` | `roll_default.json`、hdam 示例 |
| `evasionstuntcore:dodge` | `minecraft:entity.player.attack.sweep` | `dodge_default.json` |
| `evasionstuntcore:parry` | `minecraft:entity.shield.block` | 自带规格未用，留给弹反起手 |
| `evasionstuntcore:success` | `minecraft:entity.player.attack.crit` | `parry_default.json`、完美闪避示例 |

**为什么要有这一层**：资源包**不能凭空新增音效 id**。规格里的 `sound` 在服务端经
`BuiltInRegistries.SOUND_EVENT` 解析，未注册的 id 直接 WARN 跳过；声音包也只能携带注册表引用。
所以"换音色"必须有一个**已注册 id** 当锚点——这 4 个就是。

**换成自己的音频（只影响本库）**：做一个资源包，覆盖本库的 `sounds.json`。

```
你的资源包/
├─ pack.mcmeta
└─ assets/evasionstuntcore/
   ├─ sounds.json
   └─ sounds/
      ├─ roll.ogg
      └─ success.ogg
```

`pack.mcmeta`（1.21.1 的 `pack_format` 是 48）：

```json
{ "pack": { "pack_format": 48, "description": "ESC custom sounds" } }
```

`assets/evasionstuntcore/sounds.json`（只写要换的条目即可）：

```json
{
  "roll": {
    "replace": true,
    "subtitle": "sound.evasionstuntcore.roll",
    "sounds": [ { "name": "evasionstuntcore:roll" } ]
  },
  "success": {
    "replace": true,
    "sounds": [ { "name": "evasionstuntcore:success", "volume": 0.9 } ]
  }
}
```

- **`"replace": true` 必须写**。没有它，条目是**追加**到本库默认音源后面，会和原版音源随机混播
  （`SoundManager#handleRegistration`：只有新 id 或 `replace = true` 时才整体替换）。
- `"name": "evasionstuntcore:roll"` 是**文件**（`type` 省略即 `file`），解析到
  `assets/evasionstuntcore/sounds/roll.ogg`（`Sound.SOUND_LISTER = FileToIdConverter("sounds", ".ogg")`）。
- 条目里的 `volume` / `pitch` / `weight` 是**音源级**参数（与规格里的 `volume` / `pitch` 相乘）；`stream` 只给长音频用。
- 想重定向到别的事件（例如某个模组的音效）：`{ "name": "somemod:its_sound", "type": "event" }`。
- 字幕键 `sound.evasionstuntcore.*` 已在 jar 的 `en_us` / `zh_cn` 里；覆盖后想保留字幕就别删 `subtitle`。
- 生效方式：资源包放进 `resourcepacks/`，在"资源包"界面启用；改 `sounds.json`/换 ogg 后按 **F3+T** 重载即可，不必重启。

**只替换原版 id（不推荐）**：直接把 `assets/minecraft/sounds/entity/player/attack/sweep.ogg` 换掉也能听到，
但会同时改掉原版和其它模组用同一 id 的声音。

**验证**：`/playsound evasionstuntcore:roll master @s`——听得到就说明 id 注册与 `sounds.json` 都正常；
听不到先看日志有没有 `Unable to play unknown soundEvent` / 缺 ogg 的告警。
<!-- Added 2026-12-11 / 2026-12-11 新增 -->

---

## 8. 网络协议

`evasionstuntcore:stunt_fx`（S2C，`PayloadRegistrar` 协议版本 **3**）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `entityId` | VarInt | 主体实体 |
| `kindOrdinal` / `phaseOrdinal` | VarInt | `StuntKind` / `StuntPhase` 序号 |
| `durationTicks` | VarInt | START 的时长 |
| `dirX/Y/Z` | Float | 信号方向（可能全 0） |
| `startTick` | Long | 服务端 gameTime |
| `perfect` | Boolean | 是否"真的躲掉/架住" |
| `fx` | `FxDirective` | 残影 / 屏幕 / 环的全部参数（见 7.3） |

- 接收者由 `PacketDistributor.sendToPlayersTrackingEntityAndSelf` 决定，因此"他人可见"不需要逐客户端记账。
- **给包加字段的顺序**：`FxDirective` 加组件 → `StuntFxPayload` 的 codec 读写 → `ModPayloads` 里
  `event.registrar("3")` 升到下一个版本 → 客户端/服务端同步发布。版本不同会在握手阶段直接拒绝连接，不会错读包。

---

## 9. KubeJS 集成（可选）

### 9.1 加载机制

- jar 内 `kubejs.plugins.txt` 声明插件入口类，KubeJS 扫描到后调用：
  `init()` 安装脚本钩子 → `registerEvents()` 注册 `StuntEvents` → `registerBindings()` 注入全局 `StuntCore`。
- `init()` 里还订阅了本库的 `IncomingDamageCancelledEvent`，转成脚本事件 `StuntEvents.avoided`（2026-12-11 新增）。
- `StuntCore` **只在 SERVER 脚本作用域注册**（所有方法都需要 `ServerLevel`）。
- 无 KubeJS 时以上都不会发生，行为等同于"没有脚本层"。

### 9.2 事件组 `StuntEvents`

| 脚本事件 | 相位 | 时机 | 可取消 |
|---|---|---|---|
| `StuntEvents.triggered` | `start` | 动作开始 | ✅ `event.cancel()` 压制该信号的特效 |
| `StuntEvents.success` | `success` | 成功躲伤 / 弹反成功 | ✅ 同上 |
| `StuntEvents.ended` | `end` | 显式 END **或** `durationTicks` 到期 | ❌ |
| `StuntEvents.avoided` | — | 来袭伤害被某人取消（`IncomingDamageCancelledEvent`） | ❌ 仅通知 |

取消只影响特效：Java 侧监听器（如玩法模组的窗口）已经先收到信号了。
`avoided` 是 Java 事件 6.5 的脚本视图：`被取消 ≠ 被躲开`，脚本要自己结合动作模组状态再上报 `SUCCESS`。

### 9.3 事件对象属性

`triggered` / `success` / `ended`（`StuntSignalKubeEvent`）：

| 属性 | 类型 | 说明 |
|---|---|---|
| `event.entity` | 实体 / `null` | 主体；实体已离开世界时为 `null`，**务必判空** |
| `event.entityId` | int | 实体 id |
| `event.kind` | string | `roll` / `dodge` / `parry` |
| `event.phase` | string | `start` / `success` / `end` |
| `event.duration` | int | START 的时长（其它相位为 0） |
| `event.startTick` | long | 服务端 gameTime |
| `event.source` | string | 上报者 id（脚本自报的是 `evasionstuntcore:kubejs`） |
| `event.perfect` | boolean | 是否完美 |
| `event.direction` | double[] | `[x, y, z]`，无方向时全 0 |

`avoided`（`DamageCancelledKubeEvent`，2026-12-11 新增）：

| 属性 | 类型 | 说明 |
|---|---|---|
| `event.entity` | 实体 | 没有吃到伤害的实体（不会为 `null`） |
| `event.entityId` | int | 实体 id |
| `event.attacker` | 实体 / `null` | 攻击者 |
| `event.source` | string | 伤害消息 id，如 `mob` / `player` |
| `event.damageType` | string | 伤害类型 id，如 `minecraft:mob_attack` |
| `event.amount` | float | 派发结束时看到的伤害值 |
| `event.originalAmount` | float | 未被改动前的伤害值 |
| `event.byEvasionStuntCore` | boolean | `true` = 本库无敌帧挡的 |
| `event.gameTick` | long | 服务端 gameTime |
| `event.levelId` | string | 维度 id |

### 9.4 全局绑定 `StuntCore`

| 方法 | 返回 | 说明 |
|---|---|---|
| `StuntCore.emit(entity, kind, durationTicks)` | boolean | 上报 START；方向 = 实体视线 |
| `StuntCore.emitDir(entity, kind, durationTicks, dx, dy, dz)` | boolean | 上报 START 并显式指定方向（冲刺/位移方向 → 破风环朝向） |
| `StuntCore.emitSuccess(entity, kind)` | boolean | 上报 SUCCESS（`perfect=true`，时长 0 → 一个定格残影） |
| `StuntCore.emitSuccess(entity, kind, durationTicks)` | boolean | 同上，并给残影一个采样窗口（只影响客户端轨迹） |
| `StuntCore.emitEnd(entity, kind)` | boolean | 上报 END |
| `StuntCore.grantInvuln(entity, ticks)` | boolean | 授予无敌（受 `max_ticks` 限制） |
| `StuntCore.remainingInvuln(entity)` | int | 剩余无敌刻数 |
| `StuntCore.listEffects()` | Java List | 已加载规格 id（Rhino 包装，取元素见 9.7） |

- `entity` 是任意 `Entity`：玩家、怪物、女仆都可以。纯客户端实体返回 `false`。
- `kind` 传字符串 `'roll'` / `'dodge'` / `'parry'`。
- **想看到残影/环，用 `emit` / `emitDir` 并给 `durationTicks`**（残影采样窗口 = 该时长）；
  `emitSuccess` 默认时长为 0，只有一个定格残影；要拖出轨迹用 `emitSuccess` 的重载（见 §6.1 / §9.4）。
- 脚本没有"按规格 id 直接播放"的接口；换特效请改数据包 JSON。

### 9.5 示例

最小示例（完整可运行版见仓库 `examples/kubejs/server_scripts/evasion_stunt.js`）：

```js
// kubejs/server_scripts/stunt.js

// 监听
StuntEvents.triggered(event => {
    if (!event.entity) return
    console.info(`[stunt] ${event.kind}/${event.phase} dur=${event.duration} by=${event.source}`)
})

StuntEvents.success(event => {
    if (!event.entity) return
    // event.perfect 为 true 表示"真的躲掉/架住"
})

// 主动上报（这就是"外部模组判定成功 → 本库反馈"的入口）
function onPerfectDodge(player) {
    StuntCore.emitDir(player, 'dodge', 8, 0, 0, 1)   // START：8 tick 采样窗口
    StuntCore.emitSuccess(player, 'dodge')           // 可选：完美标记
    StuntCore.grantInvuln(player, 8)                 // 可选：真无敌
}
```

把外部模组的判定接进来（伪代码部分替换成实际事件/状态）：

```js
// 形态 A：外部模组提供了 KubeJS 事件
SomeModEvents.perfectDodge(event => {
    let entity = event.player
    if (entity === null) return
    let d = event.direction || [0, 0, 1]              // 伪代码：冲刺/受击方向
    StuntCore.emitDir(entity, 'dodge', 8, d[0], d[1], d[2])
    StuntCore.emitSuccess(entity, 'dodge')
})

// 形态 B：没有 KubeJS 事件，用 tick 轮询（伪代码）
let tick = 0
let last = {}
PlayerEvents.tick(event => {
    tick++
    let entity = event.player
    if (entity === null || event.level.clientSide) return
    if (!someModJustPerfectDodged(entity)) return      // ← 伪代码：外部判定
    let key = String(entity.uuid)
    if (last[key] !== undefined && tick - last[key] < 10) return
    last[key] = tick
    // KubeJS 暴露的实体速度属性；无位移就退回视线
    let dx = entity.motionX, dz = entity.motionZ
    if (dx === 0 && dz === 0) StuntCore.emit(entity, 'dodge', 8)
    else StuntCore.emitDir(entity, 'dodge', 8, dx, 0, dz)
})
```

> 不用脚本也行：只要外部模组能在判定成功时执行命令，
> `/execute as @s run evasionstuntcore emitAt @s dodge 8`（或写进数据包 function）就是同一条链路。

### 9.6 重载

| 改的东西 | 操作 |
|---|---|
| 特效 JSON | `/reload` 或 `/evasionstuntcore reload` |
| 脚本 | KubeJS 的脚本重载（具体命令以你的 KubeJS 版本为准）或 `/reload` |
| 配置 | 改 `config/evasionstuntcore-common.toml` 后重启 |

### 9.7 踩坑

1. **变量名不要撞 KubeJS 全局**：例如在回调里 `const effects = ...` 会报 `redeclaration of var effects`。
   回调内建议用 `let`，并避开 `effects` 这类全局名。
2. **`JSON.stringify(javaList)` 不是元素列表**：Rhino 会把 Java 集合打印成成员表。用 `size()` + `get(i)`，
   或 `String(x)`。`StuntCore.listEffects()` 同理。
3. `event.entity` 可能为 `null`。
4. `event.direction` 是 `double[]`，且**不保证归一化**。
5. `event.cancel()` 只在 `triggered` / `success` 有效。
6. 不要在多个 kind 之间互相上报（例：`roll` 里发 `dodge`、`dodge` 里发 `roll`）——去重只覆盖"同 tick 同 kind 同相位"。
7. `avoided` 是**通知**，在它里面 `event.cancel()` 无效；判定"这次是躲开"仍要自己结合动作模组状态（§6.5）。

### 9.8 接入"没有事件"的外部模组（以 hdam 为例）

很多动作模组既没有 KubeJS 插件，也不暴露自定义事件，只在服务端留下一个状态（例如 hdam 的翻滚 =
`Dodge.isDodging(entity)` 为真的 7 刻无敌窗口）。这种集成只有一条路：**在服务端脚本里轮询状态边沿**。

现成示例：`examples/kubejs/server_scripts/hdam_roll.js` + `examples/datapack/hdam/`
（起手环 + 完美翻滚残影 + 收势环，含 `phase: success` 规格；起手**不带**残影）。

要点：

1. `Java.loadClass('全类名')` 必须在脚本顶层调用一次（每 tick 重复加载会反复查表）。
2. `PlayerEvents.tick` 只对服务端玩家触发，且只在 `kubejs/server_scripts/`（SERVER 作用域）里有意义。
3. 用"上升沿/下降沿"而不是"每 tick 上报"：`SignalDispatcher` 的同 tick 去重挡不住跨 tick 的重复上报。
4. 起手 `emitDir(..., durationTicks)` 的时长决定残影采样窗口；把它设成动作窗口长度，残影才会覆盖全程。
5. 收尾若要有特效（环/屏幕），必须显式 `emitEnd`；到期自动 END 不播特效（见 §7.7）。
6. 只调**公开**静态成员。第三方模组的内部类名/签名不保证稳定，升级后要重新核对。
7. 想让该来源的信号用专属特效：规格里写 `"source": "evasionstuntcore:kubejs"` 并给更高的 `priority`。
8. **"完美翻滚"怎么判**：轮询只能知道"翻滚开始了"，躲没躲掉要靠 `StuntEvents.avoided`
   （= 这一下伤害被别人取消了，见 §6.5）+ 动作模组自己的窗口：

```js
// 前提：const $Dodge = Java.loadClass('com.heizer.hdam.player.Dodge')（脚本顶层一次）
let reported = {}   // uuid -> true，本次窗口只报一次

StuntEvents.avoided(event => {
    if (event.byEvasionStuntCore) return          // 本库无敌帧挡的不算躲闪
    let player = event.entity
    if (!$Dodge.isDodging(player)) return         // 不是翻滚窗口里的取消
    let key = String(player.uuid)
    if (reported[key] === true) return             // 同一窗口多段伤害只算一次
    reported[key] = true
    StuntCore.emitSuccess(player, 'roll', 5)      // 这次翻滚真的躲掉了；5 = 残影采样窗口
})
```

判定要点（重要，容易踩）：

- **真值来源用动作模组自己的窗口**（`isDodging`），不要用自己记的"翻滚开始"状态：翻滚与受击落在同一刻时，
  伤害派发可能早于 `PlayerEvents.tick`，你自己记的条目还没建立。
- **一个窗口只报一次**：窗口内多段伤害/多支箭会各触发一次 `avoided`，不去重就会刷出一串 SUCCESS
  （同 tick 的重复会被 `SignalDispatcher` 吞掉，**跨 tick 的不会**）。
- **判不出"是谁挡的"**：脚本只能知道"这一下被取消了"。翻滚窗口内如果有盾牌/别的 i-frame/脚本自己
  `event.cancel()` 同时生效，也会被算成完美翻滚。要区分只能上 mixin 抓取消者（见 §13 第 11 条）。
- **要看到反馈得自己写 `phase: success` 规格**（示例：`examples/datapack/hdam/.../hdam_roll_success.json`）；
  只发信号不写规格，画面上什么都不会发生。
- **残影挂在 `success` 规格上就只在完美闪避时出现**：起手规格不写 `afterimage` 就不会有轨迹。
  `emitSuccess` 的第 3 个参数是采样窗口（`5` = 5 刻内 5 个采样），省略则为 0 → 只有一个定格残影；
  它不影响已排的 END，也不会产生调度条目。
- **残影是纯客户端开销**：服务端只为每次信号发一个小包，采样与重绘都在客户端刻/渲染阶段完成
  （与"每 tick 一个采样"有关的成本只在客户端，且受 `effects.afterimage_max_instances` /
  `afterimage_quality` 约束）。
- 脚本里记的 `rolling` / `reported` 条目在窗口正常关闭时清理；玩家在窗口内掉线会残留一条（几十字节，可忽略；
  长期服可在 `PlayerEvents.loggedOut` 里一并清掉）。
<!-- Added 2026-12-11 / 2026-12-11 新增 -->

---

## 10. 命令

```
/evasionstuntcore emit <kind> [durationTicks] [phase]
/evasionstuntcore emitAt <targets> <kind> [durationTicks] [phase]
/evasionstuntcore grant <ticks>
/evasionstuntcore invuln
/evasionstuntcore listEffects
/evasionstuntcore reload
/evasionstuntcore sources
```

- `kind` = `roll|dodge|parry`；`phase` = `start|success|end`（写在 `durationTicks` **之后**）。
- 权限等级 2。`emit` 需要玩家执行；`emitAt` 接受选择器，控制台与函数里也能用。
- `listEffects` 会列出 id / kind / phase / source / priority / 层数，是排查"哪条规格生效"的第一站。

---

## 11. 配置

`config/evasionstuntcore-common.toml`（服务端通用）：

| 键 | 默认 | 范围 | 说明 |
|---|---|---|---|
| `signals.enabled` | `true` | — | 信号分发总开关 |
| `invulnerability.enabled` | `true` | — | 无敌帧机制总开关 |
| `invulnerability.bypass_tags` | `"minecraft:bypasses_invulnerability"` | — | 可穿透无敌的伤害类型标签，逗号分隔 |
| `invulnerability.max_ticks` | `200` | 1–72000 | 单次授予上限（安全阀） |
| `effects.enabled` | `true` | — | 特效总开关（关掉后信号照常分发） |
| `effects.afterimage_max_instances` | `32` | 0–512 | 残影全局上限（0 = 关残影） |
| `effects.afterimage_quality` | `2` | 0–2 | 0=关 / 1=位置+朝向 / 2=含四肢姿态 |
| `effects.afterimage_min_distance` | `0.5` | 0–16 | 残影离相机小于该值不绘制（第一人称防遮挡），0 = 关闭 |
| `effects.broadcast_radius` | `48` | 1–256 | 破风**粒子**广播半径（音效范围由 `volume` 决定，见 §7.3） |
| `effects.breakwind_sound` | `true` | — | 破风音效全局开关（关掉后粒子/环/屏幕照常；2026-12-11 新增） |
| `security.allow_client_report` | `false` | — | 预留：目前没有客户端上报包 |
| `events.report_cancelled_damage` | `true` | — | 是否派发 `IncomingDamageCancelledEvent` / `StuntEvents.avoided`（2026-12-11 新增） |

`config/evasionstuntcore-client.toml`（仅客户端）：

| 键 | 默认 | 说明 |
|---|---|---|
| `effects.enabled` | `true` | 本客户端是否渲染特效 |

> 开发运行（`runServer` / `runClient`）时配置在 `run/config/`。
> 新增配置键后，旧的 TOML 会被自动补齐（日志里是 `Configuration file ... is not correct. Correcting`，属正常）。

---

## 12. 扩展指南

### 12.1 新增一种特效层

1. 服务端可见部分：在 `EffectBroadcast.apply` 加一个 `case "<type>"` 解析参数。
2. 需要客户端绘制：`FxDirective` 加组件 → `StuntFxPayload` codec 读写 → `ModPayloads` 协议版本 +1。
3. 客户端：新写渲染器（参考 `WindRingRenderer`），在 `ClientSetup.init()` 注册 tick/render 监听，
   在 `ClientFxBridge` 里分发。
4. 最后把默认参数写进 `data/evasionstuntcore/effects/*.json`，并更新本文 §7.3。

### 12.2 新增一种 `StuntKind`

1. `api/StuntKind.java` 加枚举值。
2. 想让命令/脚本支持：`StuntCommands` 的提示文案、`StuntKind.byName` 自动覆盖大小写。
3. 想默认有特效：加 `data/evasionstuntcore/effects/<kind>_default.json`。

### 12.3 新增一个事件

`api/event/` 加 Event 类 → 在触发点 `NeoForge.EVENT_BUS.post(...)` → 更新本文档。
`api` 包只允许依赖 NeoForge / 原版类型。

### 12.4 让残影支持任意 `LivingEntity`（例如女仆）

`client/AfterimageRenderer` 目前只处理 `AbstractClientPlayer`：

```java
if (!(entity instanceof AbstractClientPlayer player)) return;
```

通用化思路：改用 `LivingEntity` 采样（`walkAnimation` 是 `LivingEntity` 通用），
渲染时用 `EntityRenderDispatcher#getRenderer(entity)` 取 `LivingEntityRenderer` 并重绘其 `getModel()`；
透明仍用 `RenderType.entityTranslucent(texture)` + 顶点 alpha；距离裁剪逻辑可直接复用。

---

## 13. 已知限制

1. **没有死亡/离服/换维度清理钩子**：结束事件只在"到期"或"显式 END"时触发。
   到期表会在 `gameTime` 到期时自行删除条目，不会泄漏，但想在死亡瞬间收尾请自己监听 `LivingDeathEvent`。
2. **无敌窗口不随死亡/重生清除**：attachment 随实体存在且不序列化；玩家重生后剩余刻数仍然有效。
   需要"死亡即断无敌"就自己 `InvulnerabilityApi.revoke`。
3. **没有客户端上报包**：`security.allow_client_report` 是预留配置。
4. **脚本侧没有 `registerEffect` / `playEffect`**：运行时换特效只能改数据包 JSON + `/reload`。
5. **残影只画玩家模型本体**：不含盔甲、手持物、名字牌（透明 alpha 只能用"模型顶点色"实现，见 12.4）。
6. **同 `priority` 的规格并列时没有确定性顺序**：需要稳定结果请显式分层。
7. **事件优先级方向已核实**：`HIGHEST → LOWEST`，同优先级按注册顺序（mod 加载顺序）；
   `bus 8.0.5` 的 `EventBus` 只是跳过"不接收取消"的监听器，从不中断遍历。
8. **方向不归一化**：只当作朝向使用。
9. **残影/环的"他人可见"需要联机验证**：单机已确认，多人建议双客户端自测。
10. **协议版本必须两端一致**（当前 3），否则握手拒绝。
11. **伤害被取消的通知没有"取消者"信息**：`IncomingDamageCancelledEvent` 只能说明"被取消了"，
    取消者可能是任何模组/规则/脚本；且同为 `LOWEST` 但比本库更晚注册的取消方会被漏报（2026-12-11）。
12. **END 规格上的 `afterimage` 层被忽略**：残影只能由 START 启动（见 §7.7）。
13. **资源包不能新增音效 id**：只能替换已注册 id 的音频（本库自带 4 个锚点，见 §7.8），
    或覆盖原版 id 的 ogg（会影响所有使用该 id 的模组）。

---

## 14. 故障排查

| 现象 | 先查什么 |
|---|---|
| 完全没特效 | 服务端是否收到信号（`listEffects` 看规格）；是否有对应 `(kind, phase, source)` 规格；`effects.enabled` |
| 有信号但画面上没有 | 客户端 `effects.enabled`、`afterimage_quality`；残影是否被 `afterimage_min_distance` 裁掉；环是否被相机刷掉 |
| 残影糊住第一人称 | 调大 `effects.afterimage_min_distance`（如 1.0） |
| 破风没声音 | 粒子/音效 id 是否拼错（拼错只 WARN 一次）；`effects.breakwind_sound` 是否为 `true`；该规格有没有写 `"sound": "none"`；`volume` 是否太小（它也决定可听半径）；玩家自己的「玩家」音量滑条 |
| 连不上服务器 | 两端协议版本是否一致（当前 3） |
| 脚本没反应 | 是否 `kubejs/server_scripts/`；`/evasionstuntcore sources` 看 `KubeJS integration`；脚本控制台是否报错 |
| 改 JSON 没生效 | 用 `/evasionstuntcore reload`；文件路径与 JSON 语法 |
| `StuntEvents.ended` 不出现 | 到期也会触发；若是旧版本请更新 |
| `StuntEvents.avoided` 不出现 | `events.report_cancelled_damage` 是否为 `true`；那次伤害是否**真的**被取消（DEBUG 行 `incoming damage cancelled ... byEsc=`）；取消方是否在 `LOWEST` 且比本库更晚注册（会漏报） |

排查长效方案：开发运行的服务端把日志级别调高后，本库会输出 `fx spec=... afterimage(...) screen(...) ring(...)`
与 `breakwind particles/sound ...` 的 DEBUG 行，能直接看出命中了哪条规格、参数是多少、发给了几个客户端。

---

## 15. 兼容与许可

- 目标：Minecraft 1.21.1 / NeoForge 21.1.x（`mods.toml` 声明 `neoforge >= 21.1.248`）。
- KubeJS：`2101.7.2+`（仅脚本桥；编译期依赖，运行时可缺）。
- 许可证：MIT（见仓库声明）。
- 反馈与改动：请附上"命令 + 日志 + 数据包 JSON"的最小复现，问题定位会快很多。
