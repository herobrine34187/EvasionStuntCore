package herobrine34187.evasionstuntcore.network;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import herobrine34187.evasionstuntcore.effect.FxDirective;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Payload registration and broadcast helpers.
 * 数据包注册与广播工具。
 *
 * <p>Only the tracking players (and the subject itself) receive a stunt FX packet, so effects are
 * visible to others without any custom per-client bookkeeping.
 * <p>只有追踪该实体的玩家（含本体）收到特技特效包，因此"他人可见"无需逐客户端维护。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public final class ModPayloads {
    private ModPayloads() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // Protocol version bumped 2 -> 3 because StuntFxPayload gained the wind-ring fields.
        // 协议版本 2 -> 3：StuntFxPayload 新增了破风环字段，旧版本的连接会被握手拒绝而不是错读包。
        // Changed 2026-12-09 (2, then 3) / 2026-12-09 变更（先 2 后 3）。
        PayloadRegistrar registrar = event.registrar("3");
        registrar.playToClient(
                StuntFxPayload.TYPE,
                StuntFxPayload.STREAM_CODEC,
                (payload, context) -> {
                    // Client-only class is touched lazily behind the dist check.
                    // 客户端类只在 dist 判断之后才被触碰。
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        context.enqueueWork(() -> herobrine34187.evasionstuntcore.client.ClientFxBridge.accept(payload));
                    }
                }
        );
    }

    /**
     * Send a stunt FX packet to everyone tracking the entity (plus the entity's own client).
     * 把特技特效包发给追踪该实体的所有玩家（含本体客户端）。
     *
     * <p>Changed 2026-12-09: the resolved {@link FxDirective} now travels with the packet.
     * <p>2026-12-09 变更：解析出的 {@link FxDirective} 随包一起发送。
     */
    public static void sendFx(ServerLevel level, StuntSignal signal, FxDirective directive) {
        Entity entity = level.getEntity(signal.entityId());
        if (entity == null) {
            EvasionStuntCore.LOG.debug("[EvasionStuntCore] skip FX for missing entity {}", signal.entityId());
            return;
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, StuntFxPayload.of(signal, directive));
    }
}
