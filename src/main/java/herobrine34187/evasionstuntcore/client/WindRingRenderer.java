package herobrine34187.evasionstuntcore.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.config.EscConfig;
import herobrine34187.evasionstuntcore.effect.FxDirective;
import herobrine34187.evasionstuntcore.network.StuntFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Breakwind wind ring: a translucent white annulus in world space that grows out of the actor and fades.
 * 破风空气环：世界空间的半透明白色圆环，从施术者身上向外扩张并淡出。
 *
 * <p>Ring plane / 环面:
 * <ul>
 *   <li>Normal comes from the signal direction (roll/dodge = movement direction, parry = camera facing).</li>
 *   <li>法线取信号方向（翻滚/闪避 = 移动方向，弹反 = 镜头朝向）。</li>
 *   <li>With no direction, the actor's view vector is used; a ring plane is symmetric so "behind the
 *       player" and "in front of the player" give the same visual ring.</li>
 *   <li>没有方向时退回施术者视线方向；环面是对称的，所以"朝前"与"朝后"画出来完全一样。</li>
 * </ul>
 *
 * <p>Geometry is emitted as untextured POSITION_COLOR quads through {@link RenderType#debugQuads()},
 * which is plain alpha blending with no cull - no texture, shader or model needed.
 * 几何体用 {@link RenderType#debugQuads()} 输出无贴图的 POSITION_COLOR 四边形：普通 alpha 混合、不剔除，
 * 不需要贴图/shader/模型资源。
 *
 * <p>Added 2026-12-09.
 * <p>2026-12-09 新增。
 */
public final class WindRingRenderer {
    /** One live ring. / 一个存活的环。 */
    private static final class Ring {
        private final Vec3 center;
        private final Vec3 normal;
        private final int color;
        private final float alpha;
        private final float startRadius;
        private final float endRadius;
        private final float thickness;
        private final int segments;
        private final int growTicks;
        private final int fadeTicks;
        private int age;

        private Ring(Vec3 center, Vec3 normal, FxDirective fx) {
            this.center = center;
            this.normal = normal;
            this.color = fx.ringColor();
            this.alpha = fx.ringAlpha();
            this.startRadius = fx.ringStartRadius();
            this.endRadius = fx.ringEndRadius();
            this.thickness = fx.ringThickness();
            this.segments = fx.ringSegments();
            this.growTicks = Math.max(1, fx.ringGrowTicks());
            this.fadeTicks = Math.max(1, fx.ringFadeTicks());
        }

        private int lifetime() {
            return growTicks + fadeTicks;
        }
    }

    private static final List<Ring> RINGS = new ArrayList<>();
    private static final int MAX_RINGS = 32;

    /**
     * Reused immediate buffer. Allocating a fresh {@link ByteBufferBuilder} every frame while a ring
     * lives was measurable in a spark profile (buffer construction inside the ring render path), and
     * every `endBatch()` also triggers a RenderType state setup (expensive with Iris shaders).
     * 复用的立即模式缓冲。环存活期间每帧新建 {@link ByteBufferBuilder} 在 spark 采样里可见
     * （构造缓冲出现在环渲染路径上），而且每次 `endBatch()` 都会走一次 RenderType 状态初始化
     * （装了 Iris 光影时更贵）。
     *
     * <p>Added 2026-12-11.
     * <p>2026-12-11 新增。
     */
    private static ByteBufferBuilder sharedBufferBuilder;
    private static MultiBufferSource.BufferSource sharedBuffers;

    private WindRingRenderer() {
    }

    /** Lazily creates the shared buffer source (render thread only). / 懒加载共享缓冲源（仅渲染线程）。 */
    private static MultiBufferSource.BufferSource sharedBuffers() {
        if (sharedBuffers == null) {
            sharedBufferBuilder = new ByteBufferBuilder(8192);
            sharedBuffers = MultiBufferSource.immediate(sharedBufferBuilder);
        }
        return sharedBuffers;
    }

    /** Spawns a ring for the payload's actor, using the signal direction as the ring normal. / 为包里的实体生成一个环。 */
    public static void spawn(StuntFxPayload payload) {
        FxDirective fx = payload.fx();
        if (fx == null || !fx.hasRing()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        Entity entity = minecraft.level.getEntity(payload.entityId());
        if (entity == null) {
            return;
        }

        Vec3 normal = new Vec3(payload.dirX(), payload.dirY(), payload.dirZ());
        if (normal.lengthSqr() < 1.0E-4) {
            // No reported direction (e.g. a SUCCESS signal): fall back to the actor's view vector.
            // 信号没有方向（例如 SUCCESS）：退回施术者视线方向。
            normal = entity.getViewVector(1.0F);
        }
        if (normal.lengthSqr() < 1.0E-4) {
            normal = new Vec3(0.0D, 0.0D, 1.0D);
        }

        Vec3 center = entity.position().add(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
        synchronized (RINGS) {
            RINGS.add(new Ring(center, normal.normalize(), fx));
            while (RINGS.size() > MAX_RINGS) {
                RINGS.remove(0);
            }
        }
    }

    public static void tick() {
        synchronized (RINGS) {
            Iterator<Ring> iterator = RINGS.iterator();
            while (iterator.hasNext()) {
                Ring ring = iterator.next();
                ring.age++;
                if (ring.age >= ring.lifetime()) {
                    iterator.remove();
                }
            }
        }
    }

    public static void clear() {
        synchronized (RINGS) {
            RINGS.clear();
        }
    }

    /** Draws every live ring. Called from {@code RenderLevelStageEvent.AFTER_ENTITIES}. / 绘制所有存活的环。 */
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        if (!EscConfig.COMMON.effectsEnabled.get() || !EscConfig.CLIENT.clientEffectsEnabled.get()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        synchronized (RINGS) {
            if (RINGS.isEmpty()) {
                return;
            }
        }

        Vec3 cameraPos = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        // Reuse one buffer source instead of allocating per frame. / 复用同一个缓冲源，不再每帧分配。
        // Changed 2026-12-11 / 2026-12-11 变更。
        MultiBufferSource.BufferSource buffers = sharedBuffers();
        try {
            // One buffer for every ring: debugQuads() is QUADS, which can consolidate consecutive geometry.
            // 所有环共用一个 buffer：debugQuads() 是 QUADS，可以合并连续几何。
            VertexConsumer buffer = buffers.getBuffer(RenderType.debugQuads());
            synchronized (RINGS) {
                for (Ring ring : RINGS) {
                    renderRing(poseStack, cameraPos, buffer, ring);
                }
            }
        } catch (Throwable t) {
            // A rendering bug must never crash the game loop. / 渲染 bug 绝不能崩掉游戏主循环。
            EvasionStuntCore.LOG.error("[EvasionStuntCore] wind ring render failed", t);
        } finally {
            buffers.endBatch();
            // BufferSource does not reset the shared builder; clear it so the next frame starts at 0.
            // BufferSource 不会重置共享缓冲，这里手动清空，下一帧从头写。
            // Added 2026-12-11 / 2026-12-11 新增。
            if (sharedBufferBuilder != null) {
                sharedBufferBuilder.clear();
            }
        }
    }

    private static void renderRing(PoseStack poseStack, Vec3 cameraPos,
                                   VertexConsumer buffer, Ring ring) {
        float growth = Mth.clamp((float) ring.age / (float) ring.growTicks, 0.0F, 1.0F);
        // Ease-out growth reads as a shockwave instead of a linear balloon. / 缓出扩张，更像冲击波。
        float eased = 1.0F - (1.0F - growth) * (1.0F - growth);
        float radius = Mth.lerp(eased, ring.startRadius, ring.endRadius);
        float fadeStart = ring.growTicks;
        float alphaBase = ring.age <= fadeStart
                ? 1.0F
                : 1.0F - (float) (ring.age - fadeStart) / (float) ring.fadeTicks;
        float alpha = Mth.clamp(ring.alpha * alphaBase, 0.0F, 1.0F);
        if (alpha <= 0.0F) {
            return;
        }

        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        int r = (ring.color >> 16) & 0xFF;
        int g = (ring.color >> 8) & 0xFF;
        int b = ring.color & 0xFF;

        // Orthonormal basis (u, v) for the ring plane, normal = n. / 环面正交基。
        Vec3 n = ring.normal;
        Vec3 helper = Math.abs(n.y) > 0.99D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 u = n.cross(helper).normalize();
        Vec3 v = n.cross(u).normalize();

        // `buffer` comes in as a parameter, shared by every ring in this frame.
        // `buffer` 由参数传入，同一帧的所有环共用。
        float inner = Math.max(0.0F, radius - ring.thickness);
        float outer = radius;
        int segments = Math.max(3, ring.segments);

        // The pose stack is world-oriented (camera at the origin) during this stage, so a world-space
        // basis (u, v) can be used directly - no extra rotation needed.
        // 该阶段 pose stack 是世界朝向（相机在原点），因此可以直接使用世界空间正交基 (u, v)，无需再旋转。
        poseStack.pushPose();
        poseStack.translate(ring.center.x - cameraPos.x, ring.center.y - cameraPos.y, ring.center.z - cameraPos.z);
        PoseStack.Pose pose = poseStack.last();

        for (int i = 0; i < segments; i++) {
            float a0 = (float) (Math.PI * 2.0D * i / segments);
            float a1 = (float) (Math.PI * 2.0D * (i + 1) / segments);
            float cos0 = Mth.cos(a0);
            float sin0 = Mth.sin(a0);
            float cos1 = Mth.cos(a1);
            float sin1 = Mth.sin(a1);

            // Two triangles as one quad: inner0, inner1, outer1, outer0.
            // 两个三角拼成一个四边形：内0、内1、外1、外0。
            vertex(buffer, pose, u, v, cos0, sin0, inner, a, r, g, b);
            vertex(buffer, pose, u, v, cos1, sin1, inner, a, r, g, b);
            vertex(buffer, pose, u, v, cos1, sin1, outer, a, r, g, b);
            vertex(buffer, pose, u, v, cos0, sin0, outer, a, r, g, b);
        }
        poseStack.popPose();
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 u, Vec3 v,
                               float cos, float sin, float radius, int alpha, int red, int green, int blue) {
        float x = (float) ((u.x * cos + v.x * sin) * radius);
        float y = (float) ((u.y * cos + v.y * sin) * radius);
        float z = (float) ((u.z * cos + v.z * sin) * radius);
        buffer.addVertex(pose, x, y, z).setColor(red, green, blue, alpha);
    }
}
