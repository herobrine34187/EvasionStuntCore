package herobrine34187.evasionstuntcore;

import com.mojang.logging.LogUtils;
import herobrine34187.evasionstuntcore.command.StuntCommands;
import herobrine34187.evasionstuntcore.config.EscConfig;
import herobrine34187.evasionstuntcore.core.DamageCancelObserver;
import herobrine34187.evasionstuntcore.core.InvulnerabilityManager;
import herobrine34187.evasionstuntcore.core.SignalDispatcher;
import herobrine34187.evasionstuntcore.effect.EffectRegistry;
import herobrine34187.evasionstuntcore.network.ModPayloads;
import herobrine34187.evasionstuntcore.registry.ModAttachments;
import herobrine34187.evasionstuntcore.registry.ModSounds;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.slf4j.Logger;

/**
 * Evasion Stunt Core: abstract stunt signals + server-authoritative invulnerability + data-driven FX.
 * EvasionStuntCore：抽象特技信号 + 服务端权威无敌帧 + 数据驱动特效。
 *
 * <p>Created 2026-12-09: initial skeleton (API, invulnerability, signals, effect registry, commands).
 * <p>2026-12-09 创建：初始骨架（API、无敌帧、信号、特效注册表、命令）。
 *
 * <p>Changed 2026-12-09: FX layer is real now - breakwind broadcast on the server, afterimage and
 * screen effects on the client (see {@code effect.EffectBroadcast} and {@code client.*}).
 * <p>2026-12-09 变更：特效层已真正落地——服务端破风广播、客户端残影与屏幕特效
 * （见 {@code effect.EffectBroadcast} 与 {@code client.*}）。
 */
@Mod(EvasionStuntCore.MOD_ID)
public final class EvasionStuntCore {
    public static final String MOD_ID = "evasionstuntcore";
    public static final Logger LOG = LogUtils.getLogger();

    public EvasionStuntCore(IEventBus modBus, ModContainer container) {
        ModAttachments.register(modBus);
        // Added 2026-12-11: our own sound ids, so a resource pack can replace the audio.
        // 2026-12-11 新增：本库自有音效 id，资源包可直接替换音频。
        ModSounds.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, EscConfig.COMMON_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, EscConfig.CLIENT_SPEC);

        modBus.addListener(ModPayloads::register);

        NeoForge.EVENT_BUS.addListener(InvulnerabilityManager::onIncomingDamage);
        // LOWEST + receiveCanceled, so we see the final cancellation state after every other listener.
        // LOWEST + receiveCanceled：在所有其它监听器之后读取最终的取消状态。
        // Added 2026-12-11 / 2026-12-11 新增。
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true,
                LivingIncomingDamageEvent.class, DamageCancelObserver::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(SignalDispatcher::onServerTick);
        NeoForge.EVENT_BUS.addListener(EffectRegistry::onAddReloadListener);
        NeoForge.EVENT_BUS.addListener(StuntCommands::register);

        // Client FX wiring; the client class is only resolved when this branch runs on a physical client.
        // 客户端特效接线；只有物理客户端才会执行该分支并解析客户端类。
        // Added 2026-12-09 / 2026-12-09 新增。
        if (FMLEnvironment.dist == Dist.CLIENT) {
            herobrine34187.evasionstuntcore.client.ClientSetup.init();
        }

        LOG.info("[EvasionStuntCore] loaded (mod id '{}')", MOD_ID);
    }

    /** Namespaced id inside this mod. / 本模组命名空间下的 id。 */
    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
