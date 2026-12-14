package herobrine34187.evasionstuntcore.registry;

import java.util.function.Supplier;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Sound events owned by this library, so a resource pack can replace the audio without touching code
 * or data pack specs.
 * 本库自带的音效事件：资源包可以直接替换音频，不必改代码，也不必改数据包规格。
 *
 * <p>Why they exist: a resource pack cannot invent a sound id, because every id in a spec must already
 * be registered (the sound packet carries a registry holder). By registering these four and shipping
 * {@code assets/evasionstuntcore/sounds.json} that redirects to vanilla audio, a resource pack can
 * override just this library's sounds.
 * 为什么要自带：资源包不能凭空造音效 id（规格里的 id 必须是已注册的，声音包也带的是注册表引用）。
 * 注册这四个 id 并在 {@code assets/evasionstuntcore/sounds.json} 里重定向到原版音频后，
 * 资源包就能只替换本库的声音。
 *
 * <p>{@link SoundEvent#createVariableRangeEvent} keeps the vanilla "range grows with volume" rule
 * (16 blocks, or 16 x volume above 1.0), matching what data pack specs expect.
 * 用 {@link SoundEvent#createVariableRangeEvent} 保持原版"范围随音量增长"的规则（16 格，音量 >1 时 16×volume），
 * 与数据包规格的预期一致。
 *
 * <p>Added 2026-12-11.
 * <p>2026-12-11 新增。
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, EvasionStuntCore.MOD_ID);

    /** Roll / dash whoosh. / 翻滚、冲刺的破风声。 */
    public static final Supplier<SoundEvent> ROLL = register("roll");
    /** Dodge whoosh (kept separate so packs can differentiate). / 闪避破风声（与翻滚分开，方便资源包区分）。 */
    public static final Supplier<SoundEvent> DODGE = register("dodge");
    /** Parry clang (for guard windows; the shipped defaults do not use it). / 弹反的金属声（默认规格未使用）。 */
    public static final Supplier<SoundEvent> PARRY = register("parry");
    /** A hit was avoided: success accent. / 成功躲伤/弹反成功的强调音。 */
    public static final Supplier<SoundEvent> SUCCESS = register("success");

    private ModSounds() {
    }

    private static Supplier<SoundEvent> register(String path) {
        return SOUND_EVENTS.register(path,
                () -> SoundEvent.createVariableRangeEvent(EvasionStuntCore.rl(path)));
    }

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }
}
