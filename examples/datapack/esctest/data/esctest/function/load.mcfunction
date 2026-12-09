# EvasionStuntCore dev smoke, load stage: force-load the chunk and schedule the probe.
# EvasionStuntCore 开发冒烟（load 阶段）：强制加载区块并安排探针。
# The summon happens in the scheduled function, because at "load" time the chunk may not be
# fully ready and the entity would be dropped.
# 召唤放在被调度的函数里：load 阶段区块可能还没就绪，实体会被丢掉。
say [ESCTEST] load function start
forceload add 0 0
schedule function esctest:probe 2s replace
say [ESCTEST] load function done
