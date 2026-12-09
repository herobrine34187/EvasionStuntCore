package herobrine34187.evasionstuntcore.client;

import com.mojang.blaze3d.systems.RenderSystem;

import herobrine34187.evasionstuntcore.config.EscConfig;
import herobrine34187.evasionstuntcore.effect.FxDirective;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Screen-space part of a stunt effect: a short FOV punch and a fading vignette, for the acting player only.
 * 特技特效的屏幕层：一次很短的 FOV 冲击与渐隐暗角，只作用于本体玩家。
 *
 * <p>The FOV punch is applied on {@link ViewportEvent.ComputeFov} (raw FOV, before nausea modifiers);
 * the vignette is a vanilla {@code textures/misc/vignette.png} overlay drawn on the HUD.
 * FOV 冲击挂在 {@link ViewportEvent.ComputeFov}（原始 FOV，在反胃等修正之前）；
 * 暗角则是原版 {@code textures/misc/vignette.png} 叠加到 HUD 上，不引入自定义 shader 或贴图。
 *
 * <p>Added 2026-12-09: first implementation of the {@code screen} layer.
 * <p>2026-12-09 新增：{@code screen} 层的首个实现。
 */
public final class ScreenFxController {
    private static final ResourceLocation VIGNETTE_LOCATION =
            ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");

    private static float fovPunch;
    private static int fovRemaining;
    private static int fovTotal;

    private static float vignetteStrength;
    private static int vignetteRemaining;
    private static int vignetteTotal;

    private ScreenFxController() {
    }

    /** Starts the screen layers described by the directive (already filtered to "this is me"). / 启动指令描述的屏幕层。 */
    public static void trigger(FxDirective fx) {
        if (fx == null || !fx.hasScreen()) {
            return;
        }
        if (fx.screenFov() != 0.0F) {
            fovPunch = fx.screenFov();
            fovTotal = fovRemaining = Math.max(1, fx.screenFade());
        }
        if (fx.screenVignette() > 0.0F) {
            vignetteStrength = fx.screenVignette();
            vignetteTotal = vignetteRemaining = Math.max(1, fx.screenFade());
        }
    }

    public static void clear() {
        fovPunch = 0.0F;
        fovRemaining = 0;
        fovTotal = 0;
        vignetteStrength = 0.0F;
        vignetteRemaining = 0;
        vignetteTotal = 0;
    }

    /** Client tick: decay both timers. / 客户端刻：两个计时器衰减。 */
    public static void tick() {
        if (fovRemaining > 0) {
            fovRemaining--;
        }
        if (vignetteRemaining > 0) {
            vignetteRemaining--;
        }
    }

    /** {@code ViewportEvent.ComputeFov}: add a decaying punch to the raw FOV. / 给原始 FOV 叠加一个衰减中的冲击量。 */
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (fovRemaining <= 0 || fovTotal <= 0) {
            return;
        }
        if (!EscConfig.CLIENT.clientEffectsEnabled.get() || !EscConfig.COMMON.effectsEnabled.get()) {
            return;
        }
        float factor = (float) fovRemaining / (float) fovTotal;
        event.setFOV(event.getFOV() + fovPunch * factor);
    }

    /** {@code RenderGuiEvent.Post}: draw the fading vignette over the HUD. / 在 HUD 之上绘制渐隐暗角。 */
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (vignetteRemaining <= 0 || vignetteTotal <= 0) {
            return;
        }
        if (!EscConfig.CLIENT.clientEffectsEnabled.get() || !EscConfig.COMMON.effectsEnabled.get()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui) {
            return;
        }
        float factor = (float) vignetteRemaining / (float) vignetteTotal;
        float alpha = Mth.clamp(vignetteStrength * factor, 0.0F, 1.0F);
        if (alpha <= 0.0F) {
            return;
        }

        GuiGraphics guiGraphics = event.getGuiGraphics();
        int width = guiGraphics.guiWidth();
        int height = guiGraphics.guiHeight();

        // Same sequence vanilla uses for its full-screen texture overlays (pumpkin blur / vignette).
        // 与原版全屏贴图叠加（南瓜模糊 / 暗角）完全相同的调用顺序。
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        guiGraphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        guiGraphics.blit(VIGNETTE_LOCATION, 0, 0, -90, 0.0F, 0.0F, width, height, width, height);
        guiGraphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
