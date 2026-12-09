package herobrine34187.evasionstuntcore.network;

import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.api.StuntPhase;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import herobrine34187.evasionstuntcore.effect.FxDirective;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -&gt; client stunt signal plus the FX parameters resolved from the matched spec.
 * 服务端 -&gt; 客户端 的特技信号，外加由命中规格解析出的特效参数。
 *
 * <p>The directive travels with the signal because server data packs are not synced to clients;
 * a client cannot resolve {@code data/<ns>/effects/*.json} on its own.
 * <p>指令随信号一起发送，因为服务端数据包不会同步给客户端；客户端无法自行解析
 * {@code data/<ns>/effects/*.json}。
 *
 * <p>Created 2026-12-09; changed 2026-12-09 to carry {@link FxDirective} (afterimage/screen/ring params).
 * <p>2026-12-09 创建；2026-12-09 变更为携带 {@link FxDirective}（残影/屏幕/破风环参数）。
 */
public record StuntFxPayload(
        int entityId,
        int kindOrdinal,
        int phaseOrdinal,
        int durationTicks,
        float dirX,
        float dirY,
        float dirZ,
        long startTick,
        boolean perfect,
        FxDirective fx
) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<StuntFxPayload> TYPE =
            new CustomPacketPayload.Type<>(EvasionStuntCore.rl("stunt_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StuntFxPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.entityId);
                buf.writeVarInt(payload.kindOrdinal);
                buf.writeVarInt(payload.phaseOrdinal);
                buf.writeVarInt(payload.durationTicks);
                buf.writeFloat(payload.dirX);
                buf.writeFloat(payload.dirY);
                buf.writeFloat(payload.dirZ);
                buf.writeLong(payload.startTick);
                buf.writeBoolean(payload.perfect);

                // Directive: always present, NONE when no visual layer matched.
                // 指令：总是存在，未命中视觉层时为 NONE。
                FxDirective fx = payload.fx == null ? FxDirective.NONE : payload.fx;
                buf.writeVarInt(fx.afterimageColor() & 0xFFFFFF);
                buf.writeFloat(fx.afterimageAlpha());
                buf.writeVarInt(fx.afterimageInterval());
                buf.writeVarInt(fx.afterimageFade());
                buf.writeVarInt(fx.afterimageCount());
                buf.writeFloat(fx.screenFov());
                buf.writeFloat(fx.screenVignette());
                buf.writeVarInt(fx.screenFade());

                // Wind ring (breakwind shockwave). / 破风环（破风冲击波）。
                // Added 2026-12-09 / 2026-12-09 新增。
                buf.writeVarInt(fx.ringColor() & 0xFFFFFF);
                buf.writeFloat(fx.ringAlpha());
                buf.writeFloat(fx.ringStartRadius());
                buf.writeFloat(fx.ringEndRadius());
                buf.writeFloat(fx.ringThickness());
                buf.writeVarInt(fx.ringSegments());
                buf.writeVarInt(fx.ringGrowTicks());
                buf.writeVarInt(fx.ringFadeTicks());
            },
            buf -> new StuntFxPayload(
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readLong(),
                    buf.readBoolean(),
                    new FxDirective(
                            buf.readVarInt() & 0xFFFFFF,
                            buf.readFloat(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readFloat(),
                            buf.readFloat(),
                            buf.readVarInt(),
                            buf.readVarInt() & 0xFFFFFF,
                            buf.readFloat(),
                            buf.readFloat(),
                            buf.readFloat(),
                            buf.readFloat(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt()
                    )
            )
    );

    /** Build from a signal plus its resolved directive. / 由信号与其解析出的指令构造。 */
    public static StuntFxPayload of(StuntSignal signal, FxDirective directive) {
        return new StuntFxPayload(
                signal.entityId(),
                signal.kind().ordinal(),
                signal.phase().ordinal(),
                signal.durationTicks(),
                signal.dirX(),
                signal.dirY(),
                signal.dirZ(),
                signal.startTick(),
                signal.perfect(),
                directive == null ? FxDirective.NONE : directive
        );
    }

    public StuntPhase phase() {
        StuntPhase[] values = StuntPhase.values();
        return phaseOrdinal >= 0 && phaseOrdinal < values.length ? values[phaseOrdinal] : StuntPhase.START;
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
