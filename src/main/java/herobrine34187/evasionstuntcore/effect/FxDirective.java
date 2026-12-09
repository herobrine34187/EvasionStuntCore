package herobrine34187.evasionstuntcore.effect;

/**
 * FX parameters resolved on the server from the matching {@link EffectSpec} and shipped to clients,
 * so the client never needs to read data packs itself (server data packs are not synced).
 * 服务端从命中的 {@link EffectSpec} 解析出的特效参数，随包发给客户端，
 * 这样客户端无需自己读数据包（服务端数据包本来也不会同步到客户端）。
 *
 * <p>Added 2026-12-09: created together with the server-side breakwind broadcast and the client
 * afterimage/screen renderers (previously the skeleton only forwarded the raw signal).
 * <p>2026-12-09 新增：与服务端破风广播、客户端残影/屏幕渲染一起加入（此前骨架只转发原始信号）。
 *
 * <p>Changed 2026-12-09: added the wind-ring parameters ({@code ring*}) so the breakwind shockwave
 * ring can be rendered in world space.
 * <p>2026-12-09 变更：新增破风空气环参数（{@code ring*}），用于在世界空间渲染冲击环。
 */
public record FxDirective(
        // 0xRRGGBB tint for the afterimage ghosts / 残影色调 0xRRGGBB
        int afterimageColor,
        float afterimageAlpha,
        int afterimageInterval,
        int afterimageFade,
        int afterimageCount,
        // Screen layers only ever apply to the acting player / 屏幕层只作用于本体
        float screenFov,
        float screenVignette,
        int screenFade,
        // Breakwind ring: a translucent annulus centred on the actor / 破风环：以施术者为中心的半透明圆环
        int ringColor,
        float ringAlpha,
        float ringStartRadius,
        float ringEndRadius,
        float ringThickness,
        int ringSegments,
        int ringGrowTicks,
        int ringFadeTicks
) {
    /** No visual layers matched. / 没有命中任何视觉层。 */
    public static final FxDirective NONE = new FxDirective(
            0, 0.0F, 0, 0, 0,
            0.0F, 0.0F, 0,
            0xFFFFFF, 0.0F, 1.0F, 2.0F, 0.15F, 48, 6, 8);

    public boolean hasAfterimage() {
        return afterimageCount > 0 && afterimageFade > 0 && afterimageAlpha > 0.0F;
    }

    public boolean hasScreen() {
        return screenFade > 0 && (screenFov != 0.0F || screenVignette > 0.0F);
    }

    public boolean hasRing() {
        return ringAlpha > 0.0F && ringFadeTicks > 0 && ringSegments >= 3
                && ringEndRadius > ringStartRadius;
    }
}
