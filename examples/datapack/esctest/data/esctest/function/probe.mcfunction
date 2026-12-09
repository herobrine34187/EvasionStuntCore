# EvasionStuntCore dev smoke, probe stage: spawn a zombie and emit every default spec.
# EvasionStuntCore 开发冒烟（probe 阶段）：生成僵尸并触发全部默认规格。
# The dodge signal is intentionally NOT emitted here: the smoke script emits it from the roll handler,
# which proves that scripts can push P1 signals on their own.
# 这里刻意不发 dodge：冒烟脚本在 roll 回调里用 StuntCore 发 dodge，用来证明脚本能主动上报信号。
say [ESCTEST] probe start
summon minecraft:zombie 0 100 0 {NoAI:1b,Silent:1b,Tags:["esc_test"],PersistenceRequired:1b}
execute if entity @e[type=minecraft:zombie,tag=esc_test] run say [ESCTEST] zombie spawned
execute as @e[type=minecraft:zombie,tag=esc_test] run evasionstuntcore emitAt @s roll 10 start
execute as @e[type=minecraft:zombie,tag=esc_test] run evasionstuntcore emitAt @s parry 0 start
execute as @e[type=minecraft:zombie,tag=esc_test] run evasionstuntcore emitAt @s parry 0 success
say [ESCTEST] probe done
