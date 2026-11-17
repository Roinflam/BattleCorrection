package pers.roinflam.battlecorrection.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import pers.roinflam.battlecorrection.client.trace.DamageTraceClient;
import pers.roinflam.battlecorrection.trace.TraceRecord;

import javax.annotation.Nonnull;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端：一条伤害流水（体积上限见 {@link TraceRecord#MAX_BYTES}）
 */
public class DamageTraceS2CPacket {

    private final TraceRecord record;

    public DamageTraceS2CPacket(@Nonnull TraceRecord record) {
        this.record = record;
    }

    public void encode(@Nonnull FriendlyByteBuf buf) {
        record.write(buf);
    }

    @Nonnull
    public static DamageTraceS2CPacket decode(@Nonnull FriendlyByteBuf buf) {
        return new DamageTraceS2CPacket(TraceRecord.read(buf));
    }

    public void handle(@Nonnull Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> DamageTraceClient.receive(record));
        ctx.get().setPacketHandled(true);
    }
}
