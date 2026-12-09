package herobrine34187.evasionstuntcore.effect;

import java.util.List;

import herobrine34187.evasionstuntcore.api.StuntKind;
import herobrine34187.evasionstuntcore.api.StuntPhase;
import net.minecraft.resources.ResourceLocation;

/**
 * A data-driven effect spec loaded from {@code data/<namespace>/effects/*.json}.
 * 从 {@code data/<namespace>/effects/*.json} 加载的数据驱动特效规格。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public record EffectSpec(
        ResourceLocation id,
        StuntKind kind,
        StuntPhase phase,
        String source,      // "*" = any source / "*" 表示任意来源
        int priority,
        List<EffectLayer> layers
) {
    /** Whether this spec matches the requested trigger. / 该规格是否匹配请求的触发条件。 */
    public boolean matches(StuntKind otherKind, StuntPhase otherPhase, ResourceLocation otherSource) {
        if (kind != otherKind || phase != otherPhase) {
            return false;
        }
        return "*".equals(source) || source.equals(otherSource.toString());
    }
}
