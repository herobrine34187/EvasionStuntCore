// EvasionStuntCore — KubeJS 示例脚本
// 放置于：kubejs/server_scripts/evasion_stunt.js
// 作用：① 监听本库的特技信号 ② 从脚本主动上报特技
//
// 前置：KubeJS 2101.7.2（NeoForge 1.21.1）。本模组未安装 KubeJS 时脚本层不存在，Java API 照常可用。
// 2026-12-09 创建。

// ── 1. 监听：动作开始 ────────────────────────────────────────────────
// kind = 'roll' | 'dodge' | 'parry'；phase 决定进哪个回调
StuntEvents.triggered(event => {
    const entity = event.entity          // 可能为 null（实体已离开世界）
    if (!entity) return

    const kind = event.kind              // 'roll' / 'dodge' / 'parry'
    const duration = event.duration      // 刻
    const source = event.source          // 上报者 id，如 'evasionandparrystunt'
    const dir = event.direction          // [x, y, z]，无方向时全零

    // 例：只处理某个模组发来的翻滚
    if (kind === 'roll' && source === 'evasionandparrystunt') {
        console.info(`roll started: ${duration}t dir=[${dir}]`)
    }

    // 取消 = 压制这次信号的特效（Java 侧的 StuntSignalEvent 不受影响）
    // event.cancel()
})

// ── 2. 监听：成功躲伤 / 弹反成功 ─────────────────────────────────────
StuntEvents.success(event => {
    const entity = event.entity
    if (!entity) return
    // 例：完美闪避时给一点奖励
    if (event.kind === 'roll' && event.perfect) {
        // entity.potionEffects.add('minecraft:speed', 40, 0)
    }
})

// ── 3. 监听：动作结束 ────────────────────────────────────────────────
StuntEvents.ended(event => {
    // 结束阶段不可取消
})

// ── 4. 主动上报：脚本自己实现的闪避 ──────────────────────────────────
// 场景：你用一个 KubeJS 能力实现了"按下某键就闪避"，想让本库播残影/破风
// 注意：StuntCore 只在 kubejs/server_scripts/（SERVER 作用域）可用；entity 可以是玩家/怪物/女仆。
BlockEvents.rightClicked('minecraft:stone', event => {
    const player = event.player
    // 上报一次 10 刻的翻滚，方向取视线
    StuntCore.emit(player, 'roll', 10)
    // 需要"环面朝向冲刺方向"时用 emitDir（例如 event.player.motionX/motionZ）
    // StuntCore.emitDir(player, 'dodge', 8, 0, 0, 1)
    // 同时申请 8 刻无敌（机制由本库实现，是否授予由你决定）
    StuntCore.grantInvuln(player, 8)
})

// ── 5. 主动上报：完美闪避 / 弹反成功 ─────────────────────────────────
// 例如你自己的判定逻辑认为"这次躲开了"，就发 SUCCESS，让强化特效（破风/特写）触发
// StuntCore.emitSuccess(player, 'parry')

// ── 6. 查询与调试 ────────────────────────────────────────────────────
// StuntCore.remainingInvuln(player)   -> 剩余无敌刻数
// StuntCore.listEffects()             -> 已加载的特效规格 id 列表
