package herobrine34187.evasionstuntcore.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.client.AfterimagePoseHooks;
import herobrine34187.evasionstuntcore.config.EscConfig;
import herobrine34187.evasionstuntcore.effect.FxDirective;
import herobrine34187.evasionstuntcore.network.StuntFxPayload;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Client-side afterimage renderer: samples the actor's pose while a stunt lasts and replays those
 * snapshots as translucent copies of the player model.
 * 客户端残影渲染器：特技持续期间采样动作姿态，之后把这些快照以半透明玩家模型的形态重绘出来。
 *
 * <p>Implementation notes / 实现要点:
 * <ul>
 *   <li>Samples are taken on the client tick, so the ghost trail does not depend on server timing.</li>
 *   <li>采样在客户端刻进行，因此残影轨迹不依赖服务端时序。</li>
 *   <li>Ghosts are drawn in {@code AFTER_ENTITIES} with a private buffer source, then flushed at once,
 *       so vanilla batches are never disturbed.</li>
 *   <li>They use {@link RenderType#entityTranslucent} plus the model's vertex alpha, which is the only
 *       way to get real transparency without a custom shader.</li>
 *   <li>使用 {@link RenderType#entityTranslucent} 加模型顶点 alpha；这是不写自定义 shader 时唯一能得到真透明的方式。</li>
 *   <li>Players use the captured PlayerModel snapshot; other {@code LivingEntity}s are drawn through their own
 *       {@code EntityRenderer} with a translucent render type and a vertex alpha/colour wrapper (generalised
 *       2026-12-14, round 12).</li>
 *   <li>玩家用采样的 PlayerModel 快照绘制；其它 {@code LivingEntity} 通过自己的 {@code EntityRenderer} 加半透明
 *       渲染类型与顶点 alpha/染色包装器绘制（2026-12-14 第 12 轮泛化）。</li>
 * </ul>
 *
 * <p>Added 2026-12-09: replaces the "TODO: render actual ghosts" placeholder of the skeleton.
 * <p>2026-12-09 新增：取代骨架里的 "TODO: 真正绘制残影" 占位。
 */
public final class AfterimageRenderer {
    /** One sampled pose. / 一个采样到的姿态。 */
    // Added 2026-12-23:18-25: opaque frozen pose snapshots captured with the ghost.
    // 2026-12-23:18-25 新增：随残影一起捕获的不透明定格姿态快照。
    private record Ghost(double x, double y, double z, float bodyYaw, float headYaw, float pitch,
                         float limbSwing, float limbSwingAmount, float ageInTicks, boolean crouching,
                         int bornAge, Object[] poseSnapshots) {
    }

    private static final class Session {
        private final int entityId;
        private final int color;
        private final float alpha;
        private final int interval;
        private final int fade;
        private final int maxGhosts;
        private final int durationTicks;
        private final List<Ghost> ghosts = new ArrayList<>();

        private int age;
        private int nextSampleAge;

        private Session(int entityId, FxDirective fx, int durationTicks) {
            this.entityId = entityId;
            this.color = fx.afterimageColor();
            this.alpha = fx.afterimageAlpha();
            this.interval = Math.max(1, fx.afterimageInterval());
            this.fade = Math.max(1, fx.afterimageFade());
            this.maxGhosts = Math.max(1, fx.afterimageCount());
            this.durationTicks = Math.max(1, durationTicks);
            // Age 0 is sampled by start(); the next sample is one interval later.
            // 起手（age 0）由 start() 采样，下一次采样在一个间隔之后。
            // Fixed 2026-12-09 / 2026-12-09 修正。
            this.nextSampleAge = this.interval;
        }
    }

    private static final Map<Integer, Session> SESSIONS = new HashMap<>();

    /**
     * Reused immediate buffer, same reason as the wind ring: a fresh 32 KB {@link ByteBufferBuilder}
     * every frame while ghosts fade was pure churn.
     * 复用的立即模式缓冲，原因同破风环：残影淡出期间每帧新建 32 KB {@link ByteBufferBuilder} 只是白扔。
     *
     * <p>Added 2026-12-11.
     * <p>2026-12-11 新增。
     */
    private static ByteBufferBuilder sharedBufferBuilder;
    private static MultiBufferSource.BufferSource sharedBuffers;

    private AfterimageRenderer() {
    }

    /** Lazily creates the shared buffer source (render thread only). / 懒加载共享缓冲源（仅渲染线程）。 */
    private static MultiBufferSource.BufferSource sharedBuffers() {
        if (sharedBuffers == null) {
            sharedBufferBuilder = new ByteBufferBuilder(32768);
            sharedBuffers = MultiBufferSource.immediate(sharedBufferBuilder);
        }
        return sharedBuffers;
    }

    /** Cheap check: are there any ghosts left to draw this frame? / 轻量检查：这一帧还有残影要画吗。 */
    private static boolean hasGhosts() {
        synchronized (SESSIONS) {
            for (Session session : SESSIONS.values()) {
                if (!session.ghosts.isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Starts (or restarts) the trail for the payload's entity. / 为包里的实体开始（或重启）残影。 */
    public static void start(StuntFxPayload payload) {
        FxDirective fx = payload.fx();
        if (fx == null || !fx.hasAfterimage()) {
            return;
        }
        if (EscConfig.COMMON.afterimageQuality.get() <= 0) {
            return;
        }
        Session session = new Session(payload.entityId(), fx, payload.durationTicks());
        synchronized (SESSIONS) {
            SESSIONS.put(session.entityId, session);
        }
        // Sample the starting pose right away so a very short stunt still leaves a ghost.
        // 立刻采样起手姿态，保证极短的特技也至少留下一个残影。
        sampleNow(session);
    }

    /** Drops the trail of one entity (END signal, death, dimension change). / 丢弃某实体的残影。 */
    public static void stop(int entityId) {
        synchronized (SESSIONS) {
            SESSIONS.remove(entityId);
        }
    }

    public static void clear() {
        synchronized (SESSIONS) {
            SESSIONS.clear();
        }
    }

    /** Client tick: advance ages, sample, expire. / 客户端刻：推进年龄、采样、过期清理。 */
    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            clear();
            return;
        }
        synchronized (SESSIONS) {
            if (SESSIONS.isEmpty()) {
                return;
            }
            Iterator<Session> iterator = SESSIONS.values().iterator();
            while (iterator.hasNext()) {
                Session session = iterator.next();
                session.age++;

                if (session.age < session.durationTicks && session.age >= session.nextSampleAge) {
                    sampleNow(session);
                    session.nextSampleAge = session.age + session.interval;
                }

                int age = session.age;
                session.ghosts.removeIf(ghost -> age - ghost.bornAge >= session.fade);

                if (age >= session.durationTicks && session.ghosts.isEmpty()) {
                    iterator.remove();
                }
            }
            pruneToLimit();
        }
    }

    private static void sampleNow(Session session) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        Entity entity = minecraft.level.getEntity(session.entityId);
        if (entity instanceof AbstractClientPlayer player) {
            float headYaw = Mth.wrapDegrees(player.yHeadRot - player.yBodyRot);
            session.ghosts.add(new Ghost(
                    player.getX(), player.getY(), player.getZ(),
                    player.yBodyRot, headYaw, player.getXRot(),
                    player.walkAnimation.position(1.0F), player.walkAnimation.speed(1.0F),
                    (float) player.tickCount, player.isCrouching(), session.age,
                    AfterimagePoseHooks.capture(player, 1.0F)));
        } else if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
            // Generalised 2026-12-14 (round 12): non-player living entities (e.g. TLM maids) also leave ghosts.
            // The snapshot only needs position/body yaw; the ghost is drawn through the entity's own renderer.
            // 2026-12-14 泛化（第 12 轮）：非玩家活体（如 TLM 女仆）也会留下残影。
            // 快照只需要位置/躯干 yaw；残影通过实体自己的渲染器绘制。
            session.ghosts.add(new Ghost(
                    living.getX(), living.getY(), living.getZ(),
                    living.getYRot(), 0.0F, living.getXRot(),
                    0.0F, 0.0F, (float) living.tickCount, false, session.age,
                    AfterimagePoseHooks.capture(living, 1.0F)));
        } else {
            return;
        }
        while (session.ghosts.size() > session.maxGhosts) {
            session.ghosts.remove(0);
        }
    }

    /** Global cap: drop the oldest ghost of the oldest session when over budget. / 全局上限：超限时丢最旧的残影。 */
    private static void pruneToLimit() {
        int limit = Math.max(0, EscConfig.COMMON.afterimageMaxInstances.get());
        if (limit == 0) {
            SESSIONS.clear();
            return;
        }
        int total = 0;
        for (Session session : SESSIONS.values()) {
            total += session.ghosts.size();
        }
        Iterator<Session> iterator = SESSIONS.values().iterator();
        while (total > limit && iterator.hasNext()) {
            Session session = iterator.next();
            if (session.ghosts.isEmpty()) {
                continue;
            }
            session.ghosts.remove(0);
            total--;
            if (total > limit && session.ghosts.isEmpty()) {
                iterator.remove();
            }
        }
    }

    /** Renders every live ghost. Called from {@code RenderLevelStageEvent.AFTER_ENTITIES}. / 绘制所有残影。 */
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        if (!EscConfig.COMMON.effectsEnabled.get() || !EscConfig.CLIENT.clientEffectsEnabled.get()) {
            return;
        }
        int quality = EscConfig.COMMON.afterimageQuality.get();
        if (quality <= 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        // Sessions without ghosts are still alive for a few ticks; do not even build a buffer for them.
        // 还有几刻内会话存在但已经没有残影，这时连缓冲都不必建。
        // Added 2026-12-11 / 2026-12-11 新增。
        if (!hasGhosts()) {
            return;
        }

        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        Camera camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();

        // A private buffer source keeps vanilla's entity batches untouched.
        // 私有 buffer source，避免干扰原版实体批次。
        // Changed 2026-12-11: reused instead of allocated per frame / 2026-12-11 变更：改为复用，不再每帧新建。
        MultiBufferSource.BufferSource buffers = sharedBuffers();
        try {
            synchronized (SESSIONS) {
                for (Session session : SESSIONS.values()) {
                    Entity entity = minecraft.level.getEntity(session.entityId);
                    if (entity instanceof AbstractClientPlayer player) {
                        EntityRenderer<? super AbstractClientPlayer> generic = dispatcher.getRenderer(player);
                        if (!(generic instanceof PlayerRenderer renderer)) {
                            continue;
                        }
                        ResourceLocation texture = renderer.getTextureLocation(player);
                        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
                        VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucent(texture));

                        for (Ghost ghost : session.ghosts) {
                            renderGhost(poseStack, cameraPos, model, buffer, player, session, ghost, quality);
                        }
                    } else if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
                        // Generalised 2026-12-14 (round 12): draw non-player ghosts through the entity's own
                        // EntityRenderer with a translucent render type and a vertex-alpha/colour wrapper.
                        // 2026-12-14 泛化（第 12 轮）：非玩家残影用实体自己的 EntityRenderer 绘制，
                        // 渲染类型改为半透明，并用顶点包装器乘透明度/染色。
                        @SuppressWarnings("unchecked")
                        EntityRenderer<? super net.minecraft.world.entity.LivingEntity> renderer =
                                (EntityRenderer<? super net.minecraft.world.entity.LivingEntity>) (EntityRenderer<?>) dispatcher.getRenderer(living);
                        ResourceLocation texture = renderer.getTextureLocation(living);
                        RenderType ghostType = RenderType.entityTranslucent(texture);
                        for (Ghost ghost : session.ghosts) {
                            renderLivingGhost(poseStack, cameraPos, renderer, living, session, ghost, ghostType, buffers);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            // A rendering bug must never crash the game loop. / 渲染 bug 绝不能崩掉游戏主循环。
            EvasionStuntCore.LOG.error("[EvasionStuntCore] afterimage render failed", t);
        } finally {
            buffers.endBatch();
            // Reset the shared builder for the next frame. / 为下一帧清空共享缓冲。
            // Added 2026-12-11 / 2026-12-11 新增。
            if (sharedBufferBuilder != null) {
                sharedBufferBuilder.clear();
            }
        }
    }

    /**
     * Renders one ghost of a non-player living entity through its own EntityRenderer (translucent + fading).
     * 通过实体自己的 EntityRenderer 绘制一个非玩家残影（半透明 + 淡出）。
     * Added 2026-12-14 (round 12) / 2026-12-14 新增（第 12 轮）。
     */
    private static void renderLivingGhost(PoseStack poseStack, Vec3 cameraPos,
                                          EntityRenderer<? super net.minecraft.world.entity.LivingEntity> renderer,
                                          net.minecraft.world.entity.LivingEntity entity, Session session,
                                          Ghost ghost, RenderType ghostType, MultiBufferSource delegateBuffers) {
        double minDistance = EscConfig.COMMON.afterimageMinDistance.get();
        if (minDistance > 0.0D) {
            double dx = ghost.x - cameraPos.x;
            double dz = ghost.z - cameraPos.z;
            double bodyMaxY = ghost.y + Math.max(0.2D, entity.getBbHeight());
            double dy = cameraPos.y < ghost.y ? ghost.y - cameraPos.y
                    : (cameraPos.y > bodyMaxY ? cameraPos.y - bodyMaxY : 0.0D);
            if (dx * dx + dy * dy + dz * dz < minDistance * minDistance) {
                return;
            }
        }
        float fade = 1.0F - (float) (session.age - ghost.bornAge) / (float) session.fade;
        if (fade <= 0.0F) {
            return;
        }
        int alpha = Mth.clamp((int) (session.alpha * fade * 255.0F), 0, 255);
        // Fixed 2026-12-17: complex renderers (e.g. TLM Gecko maids with held items) request several render types
        // from the MultiBufferSource in one draw. A single shared immediate BufferSource ends the previous builder
        // when another render type is requested ("Not building!"), and a renderer that throws mid-draw can leak its
        // own pose stack pushes into the level PoseStack ("Pose stack not empty"). Use one private ByteBufferBuilder
        // + BufferBuilder per requested render type for this ghost, and render on a local PoseStack so nothing can
        // unbalance the shared level PoseStack.
        // 2026-12-17 修复：复杂渲染器（如持物品的 TLM Gecko 女仆）会在一次绘制里请求多个 RenderType。单个共享的
        // immediate BufferSource 在请求另一种 RenderType 时会把前一个 builder 结束掉（"Not building!"）；而中途抛异常
        // 的渲染器会把自身的 pushPose 泄漏到关卡 PoseStack（"Pose stack not empty"）。这里改为每个被请求的
        // RenderType 使用独立的 ByteBufferBuilder + BufferBuilder，并在本地 PoseStack 上绘制，避免污染共享栈。
        Map<RenderType, ByteBufferBuilder> ghostByteBuffers = new java.util.LinkedHashMap<>();
        Map<RenderType, BufferBuilder> ghostBuilders = new java.util.LinkedHashMap<>();
        MultiBufferSource ghostBuffers = type -> {
            BufferBuilder builder = ghostBuilders.get(type);
            if (builder == null) {
                ByteBufferBuilder byteBuffer = new ByteBufferBuilder(Math.max(256, type.bufferSize()));
                builder = new BufferBuilder(byteBuffer, type.mode(), type.format());
                ghostByteBuffers.put(type, byteBuffer);
                ghostBuilders.put(type, builder);
            }
            if (type.format() == ghostType.format()) {
                return new AlphaVertexConsumer(builder, alpha, session.color);
            }
            return builder;
        };
        PoseStack localPose = new PoseStack();
        localPose.last().pose().set(poseStack.last().pose());
        localPose.last().normal().set(poseStack.last().normal());
        try {
            // Call the entity renderer directly (instead of EntityRenderDispatcher.render) so no shadow, flame or
            // hitbox passes are drawn into our ghost buffer.
            // 直接调用实体渲染器（不走 EntityRenderDispatcher.render），避免阴影/火焰/碰撞箱等附加绘制进入残影 buffer。
            // Changed 2026-12-14 (round 13) / 2026-12-14 变更（第 13 轮）。
            Vec3 offset = renderer.getRenderOffset(entity, 1.0F);
            localPose.translate(ghost.x - cameraPos.x + offset.x, ghost.y - cameraPos.y + offset.y,
                    ghost.z - cameraPos.z + offset.z);
            // Freeze extension poses around the renderer call; later live actions must not alter this ghost.
            // 在渲染器调用周围启用定格扩展姿态；后续实时动作不得改变这个残影。
            // Added 2026-12-23:18-25.
            AfterimagePoseHooks.beginGhostRender(ghost.poseSnapshots, entity, localPose, null, 1.0F);
            try {
                renderer.render(entity, ghost.bodyYaw, 1.0F, localPose, ghostBuffers, LightTexture.FULL_BRIGHT);
            } finally {
                AfterimagePoseHooks.endGhostRender(ghost.poseSnapshots, entity);
            }
        } finally {
            // Flush each private render-type buffer independently. / 独立提交每个私有 RenderType 的缓冲。
            // Added 2026-12-17 / 2026-12-17 新增。
            for (Map.Entry<RenderType, BufferBuilder> entry : ghostBuilders.entrySet()) {
                RenderType type = entry.getKey();
                BufferBuilder builder = entry.getValue();
                try {
                    MeshData mesh = builder.build();
                    if (mesh != null) {
                        type.draw(mesh);
                    }
                } catch (Throwable t) {
                    EvasionStuntCore.LOG.debug("[EvasionStuntCore] non-player ghost buffer flush failed for {}", type, t);
                }
            }
            for (ByteBufferBuilder byteBuffer : ghostByteBuffers.values()) {
                try {
                    byteBuffer.close();
                } catch (Throwable ignored) {
                    // Best-effort cleanup for a failed ghost draw. / 残影绘制失败时的尽力清理。
                }
            }
        }
    }

    /** VertexConsumer wrapper: tints every vertex with the ghost colour and multiplies its alpha. / 顶点包装器：给每个顶点染色并乘透明度。 */
    private static final class AlphaVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final int alpha;
        private final int red;
        private final int green;
        private final int blue;

        private AlphaVertexConsumer(VertexConsumer delegate, int alpha, int color) {
            this.delegate = delegate;
            this.alpha = alpha;
            this.red = (color >> 16) & 0xFF;
            this.green = (color >> 8) & 0xFF;
            this.blue = color & 0xFF;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            delegate.setColor(red, green, blue, (a * alpha) / 255);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }

    private static void renderGhost(PoseStack poseStack, Vec3 cameraPos,
                                    PlayerModel<AbstractClientPlayer> model, VertexConsumer buffer,
                                    AbstractClientPlayer player, Session session, Ghost ghost, int quality) {
        // Skip ghosts that sit almost inside the camera: in first person they would cover the screen.
        // 跳过几乎贴在相机上的残影：第一人称下它们会糊住整个画面。
        // Added 2026-12-09 / 2026-12-09 新增。
        double minDistance = EscConfig.COMMON.afterimageMinDistance.get();
        if (minDistance > 0.0D) {
            // Distance to the ghost's body volume (a 1.8-block tall column), not to its feet point,
            // so a ghost the camera is standing inside is culled too.
            // 距离取到残影"身体体积"（高 1.8 的竖直线段），而不是脚点，这样相机站在残影内部时也会被裁掉。
            double dx = ghost.x - cameraPos.x;
            double dz = ghost.z - cameraPos.z;
            double bodyMinY = ghost.y;
            double bodyMaxY = ghost.y + 1.8D;
            double dy = cameraPos.y < bodyMinY ? bodyMinY - cameraPos.y
                    : (cameraPos.y > bodyMaxY ? cameraPos.y - bodyMaxY : 0.0D);
            double distanceSqr = dx * dx + dy * dy + dz * dz;
            if (distanceSqr < minDistance * minDistance) {
                return;
            }
        }

        float fade = 1.0F - (float) (session.age - ghost.bornAge) / (float) session.fade;
        if (fade <= 0.0F) {
            return;
        }
        int alpha = Mth.clamp((int) (session.alpha * fade * 255.0F), 0, 255);

        poseStack.pushPose();
        poseStack.translate(ghost.x - cameraPos.x, ghost.y - cameraPos.y, ghost.z - cameraPos.z);
        if (ghost.crouching) {
            // PlayerRenderer#getRenderOffset crouch offset. / 对应 PlayerRenderer#getRenderOffset 的潜行偏移。
            poseStack.translate(0.0D, -2.0D / 16.0D, 0.0D);
        }
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - ghost.bodyYaw));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.scale(0.9375F, 0.9375F, 0.9375F);
        poseStack.translate(0.0F, -1.501F, 0.0F);

        model.crouching = ghost.crouching;
        // Ghosts carry no items, so neutral arm poses read better than the live "holding item" pose.
        // 残影不携带物品，因此中性手臂姿态比"手持物品"姿态更自然。
        // Added 2026-12-09 / 2026-12-09 新增。
        model.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        model.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        boolean fullPose = quality >= 2;
        // Enter the frozen pose context before setupAnim so PA/PAL layers read the sampled snapshot, not live P2 state.
        // 在 setupAnim 前进入定格姿态上下文，使 PA/PAL 图层读取采样快照而非实时 P2 状态。
        // Added 2026-12-23:18-25.
        AfterimagePoseHooks.beginGhostRender(ghost.poseSnapshots, player, poseStack, model, 1.0F);
        try {
            model.setupAnim(player,
                    fullPose ? ghost.limbSwing : 0.0F,
                    fullPose ? ghost.limbSwingAmount : 0.0F,
                    ghost.ageInTicks,
                    fullPose ? ghost.headYaw : 0.0F,
                    fullPose ? ghost.pitch : 0.0F);

            int color = (alpha << 24) | (session.color & 0xFFFFFF);
            model.renderToBuffer(poseStack, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
        } finally {
            AfterimagePoseHooks.endGhostRender(ghost.poseSnapshots, player);
            poseStack.popPose();
        }
    }
}
