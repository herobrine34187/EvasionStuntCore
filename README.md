# Evasion Stunt Core

[English summary](#english-summary) · [开发文档](docs/DEVELOPER_GUIDE.md)

> 为「闪避 / 弹反」类玩法提供基础设施的 **Minecraft 库模组**：抽象特技信号、服务端真无敌帧、
> 数据包驱动的视觉反馈（残影 / 破风 / 破风空气环 / 屏幕 FOV+暗角），以及可选的 KubeJS 脚本桥。

| 项 | 值 |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.248 及以上（21.1.x） |
| Java | 21 |
| 版本 | 0.2.0 |
| 许可证 | MIT（见 [LICENSE](LICENSE)） |
| 作者 | Herobrine34187 |
| 可选依赖 | KubeJS 2101.7.2+（仅脚本桥需要；没有也能正常跑） |

---

## 这个模组做什么 / 不做什么

它是一个**库（library mod）**，本身不提供玩法：

| 提供 | 不提供 |
|---|---|
| 「某实体发生了翻滚 / 闪避 / 弹反」的**信号**模型与广播 | 判断「这次该不该闪避」、窗口多长、冷却、位移曲线 |
| **服务端权威无敌帧**（真取消伤害，不走原版受击冷却） | 按键、体力、耐久消耗、反制效果 |
| **数据驱动特效**：残影、破风粒子/音效、破风空气环、屏幕 FOV/暗角 | 任何 UI/进度/成就 |
| **KubeJS 桥**：脚本可监听信号、也可主动上报信号 | 改变世界 tick 速率 |

调用方（玩法模组或 KubeJS 脚本）只需两件事：

```java
// 1) 上报：翻滚开始，持续 10 tick
StuntApi.emitStart(level, player, StuntKind.ROLL, 10, player.getLookAngle(), mySource);
// 2) 授予：前 8 tick 真无敌
InvulnerabilityApi.grant(player, 8, mySource);
```

特效全部由数据包 JSON 描述（见下），**不需要写任何渲染代码**。

---

## 安装

1. 安装 Minecraft 1.21.1 + NeoForge 21.1.x。
2. 把 `evasionstuntcore-<version>.jar` 放进 `mods/`。
3. 想要脚本能力，再放 KubeJS（以及它依赖的 Rhino）：**这是可选的**。

---

## 快速验证

进游戏（需 OP，权限等级 2）：

```
/evasionstuntcore emit roll              # 破风粒子音效 + 破风环 + FOV 冲击
/evasionstuntcore emit dodge             # 再加残影（残影只挂在 dodge）
/evasionstuntcore emit parry 0 success   # 弹反成功：暴击粒子 + 更大的环 + 更强的 FOV
/evasionstuntcore listEffects            # 当前加载了哪些特效规格
```

`emit` 只能由玩家执行；`emitAt <targets> <kind> [ticks] [phase]` 可对任意实体（怪物、女仆……）触发，
在服务端控制台里也能用。

---

## 默认特效一览（随 jar 提供，可用数据包覆盖）

| 触发 | 层 |
|---|---|
| `roll/start` | 破风（sweep 粒子 + 音效）+ 破风环 + FOV/暗角 |
| `dodge/start` | **残影** + 破风 + 破风环 + FOV/暗角 |
| `parry/start` | 破风环 + FOV/暗角（举盾，刻意不带粒子音效） |
| `parry/success` | 破风（crit）+ 破风环 + FOV/暗角 |

想改成自己的手感，写一个同名 JSON 放到 `data/<你的命名空间>/effects/*.json` 即可：

```jsonc
{
  "trigger": { "kind": "dodge", "phase": "start", "source": "*" },
  "priority": 100,
  "layers": [
    { "type": "afterimage", "count": 4, "intervalTicks": 2, "alpha": 0.55,
      "color": "#66CCFF", "fadeTicks": 8 },
    { "type": "ring", "color": "#FFFFFF", "alpha": 0.3,
      "radiusStart": 0.5, "radiusEnd": 2.4, "thickness": 0.3,
      "segments": 48, "growTicks": 5, "fadeTicks": 7 }
  ]
}
```

四层类型与全部参数见 [开发文档 §7](docs/DEVELOPER_GUIDE.md)。

---

## KubeJS（可选）

脚本可以监听信号，也可以**主动上报**信号——这让你能把别的模组（例如带「极限闪避」判定的模组）的结果接到本库的反馈上：

```js
// kubejs/server_scripts/stunt.js
StuntEvents.triggered(event => {
    if (!event.entity) return
    console.info(`[stunt] ${event.kind}/${event.phase} by ${event.source}`)
})

// 外部判定成功 → 触发本库的残影/破风/环/FOV
function onPerfectDodge(player) {                 // 由你的判定调用
    StuntCore.emitDir(player, 'dodge', 8, 0, 0, 1)  // START：8 tick 采样窗口
    StuntCore.emitSuccess(player, 'dodge')          // 可选：完美标记
    StuntCore.grantInvuln(player, 8)                // 可选：真无敌
}
```

完整 API、事件属性与示例见 [开发文档 §9](docs/DEVELOPER_GUIDE.md)。没有安装 KubeJS 时，脚本层自动消失，Java API 与数据包特效照常工作。
仓库里的 `examples/` 有现成示例：`examples/kubejs/server_scripts/evasion_stunt.js`，以及一个能在**没有玩家**的情况下验证服务端链路的数据包 `examples/datapack/esctest/`。

---

## 命令

```
/evasionstuntcore emit <kind> [durationTicks] [phase]
/evasionstuntcore emitAt <targets> <kind> [durationTicks] [phase]
/evasionstuntcore grant <ticks>
/evasionstuntcore invuln
/evasionstuntcore listEffects
/evasionstuntcore reload
/evasionstuntcore sources
```

`kind` = `roll|dodge|parry`，`phase` = `start|success|end`。

## 配置

`<游戏目录>/config/evasionstuntcore-common.toml`（服务端开关与上限）与
`<游戏目录>/config/evasionstuntcore-client.toml`（本客户端视觉开关），全部键见 [开发文档 §11](docs/DEVELOPER_GUIDE.md)。

最常见的两个：

| 键 | 默认 | 作用 |
|---|---|---|
| `effects.afterimage_min_distance` | `0.5` | 残影离相机小于该距离不绘制（第一人称防遮挡） |
| `effects.afterimage_quality` | `2` | `0` 关 / `1` 位置+朝向 / `2` 含四肢姿态 |

---

## 作为库使用

本模组未发布到 Maven，请先自行构建（或使用 Release 里的 jar），把它当普通依赖放进你的项目：

```gradle
dependencies {
    // 运行/编译都依赖；发布时让玩家自行安装，或用 jarJar 内嵌
    implementation files('libs/evasionstuntcore-0.2.0.jar')
}
```

API 都在 `herobrine34187.evasionstuntcore.api` 包下：`StuntApi`、`InvulnerabilityApi`、`StuntSignal`、
`StuntKind`、`StuntPhase`、`StuntSignalEvent`、`StuntEndedEvent`。

---

## 构建

```bash
./gradlew build            # 产物在 build/libs/
./gradlew runServer        # 启动开发用服务端（首次会反编译 MC，较慢）
./gradlew runClient        # 启动开发用客户端
```

首次构建需要联网下载 Minecraft/NeoForge 工件。仓库里 `libs/` 下的 KubeJS / Rhino jar **只用于编译期类型检查**
（`compileOnly`），不会被打包，也不应提交进版本库。

---

## 已知限制（完整清单见开发文档 §13）

- 特技到期会触发结束事件；**死亡/离服不会立即清理**（需要的话请自己监听死亡事件并 `revoke`）。
- 无敌窗口不随死亡/重生清除。
- 残影只绘制玩家模型本体（不含盔甲与手持物）。
- 脚本侧无「按规格 id 直接播放」的接口（`registerEffect` / `playEffect` 未实现），换特效请改数据包 JSON。
- 客户端与服务端必须使用**同一版本**（网络协议版本不匹配会拒绝连接）。

---

## 开发文档

完整参考：[docs/DEVELOPER_GUIDE.md](docs/DEVELOPER_GUIDE.md)

- Java API（信号 / 事件 / 无敌帧）与事件处理顺序
- 数据包特效系统：匹配规则、四种层的全部参数与裁剪范围、广播通道
- 网络包字段与「加字段」步骤
- KubeJS：`StuntEvents` / `StuntCore`、事件属性表、示例、重载与踩坑
- 扩展点（新增层类型 / 新增信号种类 / 新增事件）与故障排查

---

## English summary

**Evasion Stunt Core** is a Minecraft 1.21.1 / NeoForge library mod for dodge-and-parry gameplay mods.
It provides (1) an abstract stunt signal model, (2) server-authoritative invulnerability frames that
actually cancel damage, (3) data-pack driven visual feedback — afterimage ghosts, breakwind particles
（0.2.0：默认 `roll_default` 为空层，翻滚无开始音、破风环或屏幕层；闪避与弹反默认特效不变；新增始终发布的 `InvulnerabilityBlockedDamageEvent`）
and sound, a translucent breakwind ring, and a short FOV/vignette punch — and (4) an optional KubeJS
bridge that lets scripts both listen to and emit stunt signals.

It intentionally contains **no gameplay logic**: when to dodge, how long i-frames last, cooldowns,
stamina and keybinds all belong to the consuming mod.

MIT licensed. See [docs/DEVELOPER_GUIDE.md](docs/DEVELOPER_GUIDE.md) for the full API and data-pack reference.
