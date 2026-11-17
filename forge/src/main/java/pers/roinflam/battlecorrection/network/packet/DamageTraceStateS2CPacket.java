package pers.roinflam.battlecorrection.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import pers.roinflam.battlecorrection.client.trace.DamageTraceClient;

import javax.annotation.Nonnull;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端：追踪状态（正在看谁、还剩几秒），open 为真时顺便打开界面
 */
public class DamageTraceStateS2CPacket {

    private final Component watching;
    private final int secondsLeft;
    private final boolean open;

    public DamageTraceStateS2CPacket(@Nonnull Component watching, int secondsLeft, boolean open) {
        this.watching = watching;
        this.secondsLeft = secondsLeft;
        this.open = open;
    }

    public void encode(@Nonnull FriendlyByteBuf buf) {
        buf.writeComponent(watching);
        buf.writeVarInt(secondsLeft);
        buf.writeBoolean(open);
    }

    @Nonnull
    public static DamageTraceStateS2CPacket decode(@Nonnull FriendlyByteBuf buf) {
        return new DamageTraceStateS2CPacket(buf.readComponent(), buf.readVarInt(), buf.readBoolean());
    }

    public void handle(@Nonnull Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> DamageTraceClient.state(watching, secondsLeft, open));
        ctx.get().setPacketHandled(true);
    }
}
