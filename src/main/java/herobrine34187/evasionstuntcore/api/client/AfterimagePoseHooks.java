package herobrine34187.evasionstuntcore.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import herobrine34187.evasionstuntcore.EvasionStuntCore;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Public P1 hook registry for freezing animation poses into sampled afterimages.
 * P1 公开钩子注册表，用于把动画姿态定格进采样残影。
 *
 * <p>Providers receive no ownership of P1's ghost buffers or lifetime; failures are isolated per provider.
 * <p>提供方不拥有 P1 的残影缓冲或生命周期；各提供方的失败相互隔离。
 *
 * <p>Added 2026-12-23:18-25.
 * <p>2026-12-23:18-25 新增。
 */
public final class AfterimagePoseHooks {
    private static final List<AfterimagePoseProvider> PROVIDERS = new CopyOnWriteArrayList<>();

    private AfterimagePoseHooks() {
    }

    public static void register(AfterimagePoseProvider provider) {
        if (provider != null && !PROVIDERS.contains(provider)) {
            PROVIDERS.add(provider);
        }
    }

    /**
     * Captures snapshots aligned with the provider list; used while sampling a ghost on the client tick.
     * 按提供方顺序捕获快照；在客户端刻采样残影时调用。
     */
    public static Object[] capture(LivingEntity entity, float partialTick) {
        Object[] snapshots = new Object[PROVIDERS.size()];
        for (int i = 0; i < PROVIDERS.size(); i++) {
            try {
                snapshots[i] = PROVIDERS.get(i).capturePose(entity, partialTick);
            } catch (Throwable t) {
                EvasionStuntCore.LOG.warn("[EvasionStuntCore] afterimage pose capture failed", t);
            }
        }
        return snapshots;
    }

    public static void beginGhostRender(Object[] snapshots, LivingEntity entity, PoseStack poseStack,
                                        @Nullable PlayerModel<?> playerModel, float partialTick) {
        if (snapshots == null) {
            return;
        }
        int count = Math.min(snapshots.length, PROVIDERS.size());
        for (int i = 0; i < count; i++) {
            if (snapshots[i] == null) {
                continue;
            }
            try {
                PROVIDERS.get(i).beginGhostRender(snapshots[i], entity, poseStack, playerModel, partialTick);
            } catch (Throwable t) {
                // A broken pose extension must not break vanilla afterimages.
                // 姿态扩展故障不能破坏原版残影。
                EvasionStuntCore.LOG.warn("[EvasionStuntCore] afterimage pose begin failed", t);
            }
        }
    }

    public static void endGhostRender(Object[] snapshots, LivingEntity entity) {
        if (snapshots == null) {
            return;
        }
        int count = Math.min(snapshots.length, PROVIDERS.size());
        for (int i = count - 1; i >= 0; i--) {
            if (snapshots[i] == null) {
                continue;
            }
            try {
                PROVIDERS.get(i).endGhostRender(snapshots[i], entity);
            } catch (Throwable t) {
                EvasionStuntCore.LOG.warn("[EvasionStuntCore] afterimage pose end failed", t);
            }
        }
    }
}
