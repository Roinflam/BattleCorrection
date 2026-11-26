package pers.roinflam.battlecorrection.fabric.platform;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import pers.roinflam.battlecorrection.fabric.client.FabricClientNetwork;
import pers.roinflam.battlecorrection.fabric.network.FabricNetwork;
import pers.roinflam.battlecorrection.platform.PlatformNetwork;

/**
 * 客户端那两个方法只在客户端被调，实现放在 {@link FabricClientNetwork}；专用服加载这个类时不会解析到它。
 */
public final class FabricPlatformNetwork implements PlatformNetwork {

    @Override
    public void sendToPlayer(ServerPlayer player, Object packet) {
        // 假玩家和别的模组拼出来的假连接没有协商过的频道，发了也收不到
        if (player instanceof FakePlayer || player.connection == null) {
            return;
        }
        ServerPlayNetworking.send(player, FabricNetwork.channelOf(packet.getClass()), FabricNetwork.encode(packet));
    }

    @Override
    public void sendToServer(Object packet) {
        FabricClientNetwork.send(packet);
    }

    @Override
    public boolean canSendToServer() {
        return FabricClientNetwork.canSendToServer();
    }
}
