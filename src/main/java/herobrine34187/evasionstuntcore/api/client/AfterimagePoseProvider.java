package herobrine34187.evasionstuntcore.api.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.Nullable;

/**
 * Optional extension that freezes a render-time pose into every afterimage sample.
 * 可选扩展：将渲染期姿态定格进每个残影采样。
 *
 * <p>The snapshot object is opaque to P1 and must be immutable. Capture runs on client ticks; begin/end run around
 * each ghost draw on the render thread. A provider must restore any thread-local state in endGhostRender.
 * <p>快照对象对 P1 不透明且必须不可变。capture 在客户端刻调用；begin/end 在渲染线程围绕每次残影绘制调用。
 * 提供方必须在 endGhostRender 中恢复任何线程局部状态。
 *
 * <p>Added 2026-12-23:18-25 for P4 frozen afterimage poses.
 * <p>2026-12-23:18-25 为 P4 残影定格姿态新增。
 */
public interface AfterimagePoseProvider {
    /**
     * Captures immutable pose data at trail sampling time; null means this ghost needs no extension pose.
     * 在残影采样时刻捕获不可变姿态；返回 null 表示该残影不需要扩展姿态。
     */
    @Nullable
    Object capturePose(LivingEntity entity, float partialTick);

    /**
     * Called before the ghost's model setup/draw. May replace live animations via thread-local context.
     * 在残影模型 setup/绘制前调用；可通过线程局部上下文替换实时动画。
     */
    default void beginGhostRender(Object snapshot, LivingEntity entity, PoseStack poseStack,
                                  @Nullable PlayerModel<?> playerModel, float partialTick) {
    }

    /**
     * Called in finally after the ghost draw. Must undo beginGhostRender state.
     * 在残影绘制的 finally 中调用，必须撤销 beginGhostRender 的状态。
     */
    default void endGhostRender(Object snapshot, LivingEntity entity) {
    }
}
