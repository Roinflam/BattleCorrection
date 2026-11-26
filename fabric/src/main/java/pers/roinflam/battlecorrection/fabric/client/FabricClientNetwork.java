package pers.roinflam.battlecorrection.fabric.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import pers.roinflam.battlecorrection.fabric.network.FabricHandshake;
import pers.roinflam.battlecorrection.network.PacketContext;
import pers.roinflam.battlecorrection.network.packet.ChunkedS2CPacket;
import pers.roinflam.battlecorrection.network.packet.OpenItemEditorS2CPacket;
import pers.roinflam.battlecorrection.network.packet.RequestNbtEditC2SPacket;

import java.util.function.BiConsumer;

/** 客户端的收包处理器和发包。包类型已由主入口两端都登记过，这里只挂处理器。 */
public final class FabricClientNetwork {

    private static boolean registered;

    private FabricClientNetwork() {
    }

    public static synchronized void register() {
        if (registered) {
            throw new IllegalStateException("客户端收包处理器已经挂过了");
        }
        registered = true;

        // 不挂这个处理器的话服务端的握手任务等不到回包，连接会停在配置阶段
        ClientConfigurationNetworking.registerGlobalReceiver(FabricHandshake.Hello.TYPE,
                (hello, context) -> context.responseSender().sendPacket(FabricHandshake.Reply.current()));

        clientReceiver(OpenItemEditorS2CPacket.TYPE, OpenItemEditorS2CPacket::handle);
        clientReceiver(ChunkedS2CPacket.TYPE, ChunkedS2CPacket::handle);
    }

    // Fabric 在客户端主线程上调游戏阶段的处理器
    private static <T extends CustomPacketPayload> void clientReceiver(CustomPacketPayload.Type<T> type,
                                                                     BiConsumer<T, PacketContext> handler) {
        ClientPlayNetworking.registerGlobalReceiver(type, (payload, context) ->
                handler.accept(payload, new PacketContext(false, null, context.player().registryAccess())));
    }

    public static void send(CustomPacketPayload packet) {
        ClientPlayNetworking.send(packet);
    }

    /** 服务端没装本模组时它不会声明能收本模组的包。 */
    public static boolean canSendToServer() {
        return ClientPlayNetworking.canSend(RequestNbtEditC2SPacket.TYPE);
    }
}
