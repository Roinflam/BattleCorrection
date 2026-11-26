package pers.roinflam.battlecorrection.forge;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import pers.roinflam.battlecorrection.network.ModNetwork;
import pers.roinflam.battlecorrection.network.PacketContext;
import pers.roinflam.battlecorrection.network.packet.ChunkedC2SPacket;
import pers.roinflam.battlecorrection.network.packet.ChunkedS2CPacket;
import pers.roinflam.battlecorrection.network.packet.DamageTraceS2CPacket;
import pers.roinflam.battlecorrection.network.packet.DamageTraceStateS2CPacket;
import pers.roinflam.battlecorrection.network.packet.OpenItemEditorS2CPacket;
import pers.roinflam.battlecorrection.network.packet.RequestNbtEditC2SPacket;
import pers.roinflam.battlecorrection.network.packet.SetCurioSlotsC2SPacket;
import pers.roinflam.battlecorrection.utils.LogUtil;
import pers.roinflam.battlecorrection.utils.Reference;

import java.util.function.Supplier;

/**
 * Forge 的网络通道。通道名、协议号、七种包的编号和编解码函数和线上版本逐字节一致：
 * 编号按注册顺序从 0 起分配，顺序一变新旧版本就互相解错包，新包只能往最后加。
 */
public final class ForgeNetwork {

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Reference.MOD_ID, "main"),
            () -> ModNetwork.PROTOCOL_VERSION,
            ModNetwork.PROTOCOL_VERSION::equals,
            ModNetwork.PROTOCOL_VERSION::equals
    );

    private static int nextId = 0;

    private ForgeNetwork() {
    }

    /**
     * 注册所有网络包（入口构造时调用，两端都要）
     */
    public static void register() {
        CHANNEL.messageBuilder(OpenItemEditorS2CPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OpenItemEditorS2CPacket::encode)
                .decoder(OpenItemEditorS2CPacket::decode)
                .consumerMainThread((msg, ctx) -> msg.handle(context(ctx)))
                .add();

        CHANNEL.messageBuilder(SetCurioSlotsC2SPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SetCurioSlotsC2SPacket::encode)
                .decoder(SetCurioSlotsC2SPacket::decode)
                .consumerMainThread((msg, ctx) -> msg.handle(context(ctx)))
                .add();

        CHANNEL.messageBuilder(RequestNbtEditC2SPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RequestNbtEditC2SPacket::encode)
                .decoder(RequestNbtEditC2SPacket::decode)
                .consumerMainThread((msg, ctx) -> msg.handle(context(ctx)))
                .add();

        // 保存物品 / 保存 NBT / 打开 NBT 编辑器这三种包不直接注册到通道上：它们的内层编解码只给分片层用。
        // 直接注册的话，任何玩家都能绕开分片层的权限和体积检查，凭一个声明了超大数组长度的小包让服务端分配巨额内存。
        // 分片传输：两个方向各一个类（SimpleChannel 按类找编解码器，同一个类不能注册两个方向）
        CHANNEL.messageBuilder(ChunkedC2SPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ChunkedC2SPacket::encode)
                .decoder(ChunkedC2SPacket::decode)
                .consumerMainThread((msg, ctx) -> msg.handle(context(ctx)))
                .add();
        CHANNEL.messageBuilder(ChunkedS2CPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ChunkedS2CPacket::encode)
                .decoder(ChunkedS2CPacket::decode)
                .consumerMainThread((msg, ctx) -> msg.handle(context(ctx)))
                .add();

        // 伤害追踪：流水和状态，都是服务端发给客户端
        CHANNEL.messageBuilder(DamageTraceS2CPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DamageTraceS2CPacket::encode)
                .decoder(DamageTraceS2CPacket::decode)
                .consumerMainThread(DamageTraceS2CPacket::handle)
                .add();
        CHANNEL.messageBuilder(DamageTraceStateS2CPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DamageTraceStateS2CPacket::encode)
                .decoder(DamageTraceStateS2CPacket::decode)
                .consumerMainThread(DamageTraceStateS2CPacket::handle)
                .add();

        LogUtil.info("网络通道注册完成，共 " + nextId + " 种网络包");
    }

    private static PacketContext context(Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        return new PacketContext(context.getDirection().getReceptionSide().isServer(), context.getSender());
    }
}
