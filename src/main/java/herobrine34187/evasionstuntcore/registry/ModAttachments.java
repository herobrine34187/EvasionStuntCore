package herobrine34187.evasionstuntcore.registry;

import java.util.function.Supplier;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.core.InvulnData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * NeoForge attachment types (replaces the legacy Capability API).
 * NeoForge Attachment 类型（取代旧 Capability API）。
 *
 * <p>Created 2026-12-09: invulnerability attachment.
 * <p>2026-12-09 创建：无敌帧 attachment。
 */
public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, EvasionStuntCore.MOD_ID);

    /** Not serializable on purpose: a relog must not restore a stale invulnerability window. */
    /** 刻意不序列化：重新登录不应恢复过期的无敌窗口。 */
    public static final Supplier<AttachmentType<InvulnData>> INVULNERABILITY = ATTACHMENT_TYPES.register(
            "invulnerability", () -> AttachmentType.builder(InvulnData::new).build());

    private ModAttachments() {
    }

    public static void register(IEventBus modBus) {
        ATTACHMENT_TYPES.register(modBus);
    }
}
