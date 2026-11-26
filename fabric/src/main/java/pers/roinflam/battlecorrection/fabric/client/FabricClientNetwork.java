package pers.roinflam.battlecorrection.fabric.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import pers.roinflam.battlecorrection.fabric.network.FabricHandshake;
import pers.roinflam.battlecorrection.fabric.network.FabricNetwork;
import pers.roinflam.battlecorrection.network.PacketContext;
import pers.roinflam.battlecorrection.network.packet.RequestNbtEditC2SPacket;

import java.util.concurrent.CompletableFuture;

/** 客户端的收包处理器、登录握手的回包和发包。频道由主入口登记过，这里只挂处理器。 */
public final class FabricClientNetwork {

    private static boolean registered;

    private FabricClientNetwork() {
    }

    public static synchronized void register() {
        if (registered) {
            throw new IllegalStateException("客户端收包处理器已经挂过了");
        }
        registered = true;

        // 不挂这个的话，服务端的登录查询得到「没听懂」，会当成没装本模组断开。只回协议号，核对由服务端做。
        ClientLoginNetworking.registerGlobalReceiver(FabricHandshake.CHANNEL,
                (client, handler, buf, listenerAdder) -> CompletableFuture.completedFuture(FabricHandshake.currentProtocol()));

        for (FabricNetwork.Entry<?> entry : FabricNetwork.TO_CLIENT) {
            clientReceiver(entry);
        }
    }

    // 处理器在网络线程上被调：包体在这里解完，处理转到客户端主线程
    private static <T> void clientReceiver(FabricNetwork.Entry<T> entry) {
        ClientPlayNetworking.registerGlobalReceiver(entry.id(), (client, handler, buf, responseSender) -> {
            T packet = entry.decoder().apply(buf);
            client.execute(() -> entry.handler().accept(packet, new PacketContext(false, null)));
        });
    }

    public static void send(Object packet) {
        ClientPlayNetworking.send(FabricNetwork.channelOf(packet.getClass()), FabricNetwork.encode(packet));
    }

    /** 服务端没装本模组时不会声明能收本模组的频道。 */
    public static boolean canSendToServer() {
        return ClientPlayNetworking.canSend(FabricNetwork.channelOf(RequestNbtEditC2SPacket.class));
    }
}
