// EvasionStuntCore — hdam (Heizer's Dungeons & Monstrosities) roll bridge example.
// EvasionStuntCore — hdam（Heizer's Dungeons & Monstrosities）翻滚桥接示例。
//
// 放置于 / Put at: kubejs/server_scripts/hdam_roll.js
// 配套数据包 / Companion data pack: examples/datapack/hdam/
// 前置 / Requires: KubeJS 2101.7.2+, hdam's own roll enabled (hdam config `dodgeRoll`, default true).
//
// 它做什么 / What it does:
//   ① 轮询 hdam 的翻滚窗口 → 起手 emitDir(roll, 7)（破风 + 环 + FOV），收尾 emitEnd(roll)（收势环）。
//   ② 监听 StuntEvents.avoided（伤害被取消）→ 若还在 hdam 窗口内，就是一次完美翻滚
//      → emitSuccess(roll, 5)：SUCCESS 带 5 刻采样窗口，残影只在这里出现。
//   (1) polls hdam's roll window for the START/END signals, (2) turns a cancelled hit inside that
//   window into a SUCCESS signal that owns the afterimage trail. Only a perfect dodge leaves ghosts.
//   See DEVELOPER_GUIDE §6.1, §6.5 and §9.8.
//
// 注意 / Caveat:
//   Dodge 是 hdam 的内部类，不是它承诺的 API。hdam 升级后请重新用 javap 核对类名与方法签名。
//   Dodge is hdam's internal class, not a published API. Re-verify the class and method names with
//   javap after every hdam update.
//
// 2026-12-11 创建 / created 2026-12-11.
const $Dodge = Java.loadClass('com.heizer.hdam.player.Dodge')
// uuid -> { dx, dz }：起手方向，用作环面法线 / launch direction used as the ring normal
let rolling = {}
// uuid -> true：本次翻滚窗口已经上报过 SUCCESS，避免多段伤害刷屏（窗口关闭时清理）
// uuid -> true: SUCCESS already reported for this window (cleared when the window closes)
let reported = {}
PlayerEvents.tick(event => {
    let player = event.player
    if (player === null) return
    let key = String(player.uuid)
    let dodging = $Dodge.isDodging(player)      // hdam 的 7 刻无敌窗口 / hdam's 7-tick i-frame window
    if (!dodging) {
        // 下降沿：收尾。到期自动 END 不播特效，所以这里显式发 END 才有收势环。
        // Falling edge: END. The auto-END on expiry plays no FX, so send END explicitly for the ring.
        if (rolling[key] !== undefined) {
            delete rolling[key]
            StuntCore.emitEnd(player, 'roll')
        }
        if (reported[key] !== undefined) {
            delete reported[key]
        }
        return
    }
    if (rolling[key] === undefined) {
        // 上升沿：起手。durationTicks = 7 = 无敌窗口长度，决定自动 END 的时刻；
        // 起手规格里没有 afterimage，所以正常翻滚不会留下残影（残影只挂在完美闪避上）。
        // Rising edge: START. durationTicks 7 = the i-frame window, which schedules the auto-END;
        // the START spec carries no afterimage, so a normal roll leaves no ghosts.
        rolling[key] = { dx: player.motionX, dz: player.motionZ }
        StuntCore.emitDir(player, 'roll', 7, rolling[key].dx, 0, rolling[key].dz)
    }
})
// 完美翻滚 / perfect dodge:
// avoided = "这一下伤害被某人取消了"。若此刻 hdam 的窗口仍然有效，那这次翻滚就躲掉了它。
// avoided = "someone cancelled this hit". If hdam's window is still active, this roll avoided it.
//
// 判定用的是 hdam 自己的窗口，而不是我们记的 rolling[key]：翻滚与受击落在同一刻时，
// rolling 条目可能还没建立（伤害派发早于 PlayerTickEvent.Post），用窗口判断不会漏。
// The hdam window (not our rolling map) is the source of truth: a hit in the very tick the roll
// starts can arrive before PlayerEvents.tick created the entry.
// 2026-12-11 新增 / added 2026-12-11.
StuntEvents.avoided(event => {
    if (event.byEvasionStuntCore) return        // 本库无敌帧挡的，不算躲闪 / not a dodge
    let player = event.entity
    if (player === null) return
    let key = String(player.uuid)
    if (!$Dodge.isDodging(player)) return       // 不在翻滚窗口内 / not inside the roll window
    if (reported[key] === true) return          // 同一窗口只报一次 / once per window
    reported[key] = true
    // 第 3 个参数 = 残影采样窗口（只影响客户端轨迹，不产生调度条目）。0 或省略 = 一个定格残影。
    // 3rd argument = afterimage sampling window (client trails only, no scheduled entry). 0/omitted = one ghost.
    StuntCore.emitSuccess(player, 'roll', 5)
})