package pers.roinflam.battlecorrection.fabric.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import pers.roinflam.battlecorrection.network.PacketContext;
import pers.roinflam.battlecorrection.network.packet.ChunkedC2SPacket;
import pers.roinflam.battlecorrection.network.packet.ChunkedS2CPacket;
import pers.roinflam.battlecorrection.network.packet.OpenItemEditorS2CPacket;
import pers.roinflam.battlecorrection.network.packet.RequestNbtEditC2SPacket;
import pers.roinflam.battlecorrection.network.packet.SetCurioSlotsC2SPacket;
import pers.roinflam.battlecorrection.utils.LogUtil;

import java.util.function.BiConsumer;

/**
 * 包类型两端都登记，服务端的收包处理器和握手也在这里挂；客户端的收包处理器由客户端入口挂（{@code FabricClientNetwork}）。
 * 和 NeoForge 一样是 5 种，分片的三种内层包不登记（见 {@code ModNetwork}）。
 */
public final class FabricNetwork {

    private static boolean registered;

    private FabricNetwork() {
    }

    public static synchronized void register() {
        if (registered) {
            throw new IllegalStateException("网络包已经登记过了");
        }
        registered = true;

        PayloadTypeRegistry.playS2C().register(OpenItemEditorS2CPacket.TYPE, OpenItemEditorS2CPacket.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ChunkedS2CPacket.TYPE, ChunkedS2CPacket.STREAM_CODEC);

        serverReceiver(SetCurioSlotsC2SPacket.TYPE, SetCurioSlotsC2SPacket.STREAM_CODEC, SetCurioSlotsC2SPacket::handle);
        serverReceiver(RequestNbtEditC2SPacket.TYPE, RequestNbtEditC2SPacket.STREAM_CODEC, RequestNbtEditC2SPacket::handle);
        serverReceiver(ChunkedC2SPacket.TYPE, ChunkedC2SPacket.STREAM_CODEC, ChunkedC2SPacket::handle);

        PayloadTypeRegistry.configurationS2C().register(FabricHandshake.Hello.TYPE, FabricHandshake.Hello.STREAM_CODEC);
        PayloadTypeRegistry.configurationC2S().register(FabricHandshake.Reply.TYPE, FabricHandshake.Reply.STREAM_CODEC);
        ServerConfigurationConnectionEvents.CONFIGURE.register(FabricNetwork::onConfigure);
        ServerConfigurationNetworking.registerGlobalReceiver(FabricHandshake.Reply.TYPE,
                (reply, context) -> onReply(reply, context.networkHandler()));

        LogUtil.info("网络包登记完成，共 5 种；已启用 Fabric 版本握手（协议 " + FabricHandshake.Hello.current().protocol() + "）");
    }

    // Fabric 在服务端主线程上调游戏阶段的处理器，和 NeoForge 默认的执行线程一致
    private static <T extends CustomPacketPayload> void serverReceiver(CustomPacketPayload.Type<T> type,
                                                                     StreamCodec<RegistryFriendlyByteBuf, T> codec,
                                                                     BiConsumer<T, PacketContext> handler) {
        PayloadTypeRegistry.playC2S().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (payload, context) ->
                handler.accept(payload, new PacketContext(true, context.player(), context.player().registryAccess())));
    }

    /**
     * 单人游戏的房主不核（同一个进程）；客户端没登记握手包就是没装本模组，直接断开；否则排一个握手任务等回包。
     * 在网络线程上执行，不碰服务器状态。
     */
    private static void onConfigure(ServerConfigurationPacketListenerImpl handler, MinecraftServer server) {
        if (server.isSingleplayerOwner(handler.getOwner())) {
            return;
        }
        if (!ServerConfigurationNetworking.canSend(handler, FabricHandshake.Hello.TYPE)) {
            LogUtil.info("拒绝连接：" + handler.getOwner().getName() + " 的客户端没有安装战斗修正");
            handler.disconnect(Component.literal(
                    "此服务器需要安装战斗修正（BattleCorrection）模组，请安装与服务器相同的版本后重新连接。\n"
                            + "This server requires the BattleCorrection mod. Install the same version as the server and reconnect."));
            return;
        }
        handler.addTask(new FabricHandshake.Task());
    }

    private static void onReply(FabricHandshake.Reply reply, ServerConfigurationPacketListenerImpl handler) {
        if (reply.matchesCurrent()) {
            handler.completeTask(FabricHandshake.Task.TYPE);
            return;
        }
        String server = FabricHandshake.Hello.current().protocol();
        LogUtil.info("拒绝连接：" + handler.getOwner().getName() + " 的战斗修正网络协议为 " + reply.protocol()
                + "，服务器为 " + server);
        handler.disconnect(Component.literal(
                "战斗修正（BattleCorrection）的版本与服务器不一致，请安装与服务器相同的版本。"
                        + "（网络协议：客户端 " + reply.protocol() + "，服务器 " + server + "）\n"
                        + "BattleCorrection version mismatch. Install the same version as the server. "
                        + "(network protocol: client " + reply.protocol() + ", server " + server + ")"));
    }
}
