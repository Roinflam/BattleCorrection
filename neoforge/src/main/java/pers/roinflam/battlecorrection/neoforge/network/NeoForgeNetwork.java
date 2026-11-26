package pers.roinflam.battlecorrection.neoforge.network;

import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import pers.roinflam.battlecorrection.network.ModNetwork;
import pers.roinflam.battlecorrection.network.PacketContext;
import pers.roinflam.battlecorrection.network.packet.ChunkedC2SPacket;
import pers.roinflam.battlecorrection.network.packet.ChunkedS2CPacket;
import pers.roinflam.battlecorrection.network.packet.OpenItemEditorS2CPacket;
import pers.roinflam.battlecorrection.network.packet.RequestNbtEditC2SPacket;
import pers.roinflam.battlecorrection.network.packet.SetCurioSlotsC2SPacket;
import pers.roinflam.battlecorrection.utils.LogUtil;

import javax.annotation.Nonnull;

/** 在 NeoForge 上登记本模组的包；处理方法默认在主线程跑（和 1.20.1 的 consumerMainThread 一样）。 */
public final class NeoForgeNetwork {

    private NeoForgeNetwork() {
    }

    // 两端都会收到，登记顺序两端一致；分片的三种内层包不登记（见 ModNetwork）
    public static void register(@Nonnull RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(ModNetwork.PROTOCOL_VERSION);

        registrar.playToClient(OpenItemEditorS2CPacket.TYPE, OpenItemEditorS2CPacket.STREAM_CODEC, (p, ctx) -> p.handle(context(ctx)));
        registrar.playToServer(SetCurioSlotsC2SPacket.TYPE, SetCurioSlotsC2SPacket.STREAM_CODEC, (p, ctx) -> p.handle(context(ctx)));
        registrar.playToServer(RequestNbtEditC2SPacket.TYPE, RequestNbtEditC2SPacket.STREAM_CODEC, (p, ctx) -> p.handle(context(ctx)));
        // 分片传输两个方向各一个类型，收包时还要再核一次方向（见 ChunkedPacket）
        registrar.playToServer(ChunkedC2SPacket.TYPE, ChunkedC2SPacket.STREAM_CODEC, (p, ctx) -> p.handle(context(ctx)));
        registrar.playToClient(ChunkedS2CPacket.TYPE, ChunkedS2CPacket.STREAM_CODEC, (p, ctx) -> p.handle(context(ctx)));

        LogUtil.info("网络包登记完成，共 5 种");
    }

    private static PacketContext context(IPayloadContext ctx) {
        boolean toServer = ctx.flow() == PacketFlow.SERVERBOUND;
        ServerPlayer sender = toServer && ctx.player() instanceof ServerPlayer player ? player : null;
        return new PacketContext(toServer, sender, ctx.player().registryAccess());
    }
}
