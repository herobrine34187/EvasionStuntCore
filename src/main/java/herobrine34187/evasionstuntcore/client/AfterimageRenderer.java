package herobrine34187.evasionstuntcore.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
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
 *   <li>MVP supports players only (P2 actors); other {@code LivingEntity}s need a generalised pass (see P3).</li>
 *   <li>MVP 只支持玩家（P2 的主体）；其它 {@code LivingEntity} 需要通用化处理（见 P3）。</li>
 * </ul>
 *
 * <p>Added 2026-12-09: replaces the "TODO: render actual ghosts" placeholder of the skeleton.
 * <p>2026-12-09 新增：取代骨架里的 "TODO: 真正绘制残影" 占位。
 */
public final class AfterimageRenderer {
    /** One sampled pose. / 一个采样到的姿态。 */
    private record Ghost(double x, double y, double z, float bodyYaw, float headYaw, float pitch,
                         float limbSwing, float limbSwingAmount, float ageInTicks, boolean crouching,
                         int bornAge) {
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

    private AfterimageRenderer() {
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
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        float headYaw = Mth.wrapDegrees(player.yHeadRot - player.yBodyRot);
        session.ghosts.add(new Ghost(
                player.getX(), player.getY(), player.getZ(),
                player.yBodyRot, headYaw, player.getXRot(),
                player.walkAnimation.position(1.0F), player.walkAnimation.speed(1.0F),
                (float) player.tickCount, player.isCrouching(), session.age));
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

        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        Camera camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();

        // A private buffer source keeps vanilla's entity batches untouched.
        // 私有 buffer source，避免干扰原版实体批次。
        MultiBufferSource.BufferSource buffers = MultiBufferSource.immediate(new ByteBufferBuilder(32768));
        try {
            synchronized (SESSIONS) {
                for (Session session : SESSIONS.values()) {
                    Entity entity = minecraft.level.getEntity(session.entityId);
                    if (!(entity instanceof AbstractClientPlayer player)) {
                        continue;
                    }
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
                }
            }
        } catch (Throwable t) {
            // A rendering bug must never crash the game loop. / 渲染 bug 绝不能崩掉游戏主循环。
            EvasionStuntCore.LOG.error("[EvasionStuntCore] afterimage render failed", t);
        } finally {
            buffers.endBatch();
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
        model.setupAnim(player,
                fullPose ? ghost.limbSwing : 0.0F,
                fullPose ? ghost.limbSwingAmount : 0.0F,
                ghost.ageInTicks,
                fullPose ? ghost.headYaw : 0.0F,
                fullPose ? ghost.pitch : 0.0F);

        int color = (alpha << 24) | (session.color & 0xFFFFFF);
        model.renderToBuffer(poseStack, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
        poseStack.popPose();
    }
}
