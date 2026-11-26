package pers.roinflam.battlecorrection.neoforge.platform;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import pers.roinflam.battlecorrection.platform.PlatformNetwork;

/** NeoForge 的握手保证两端装的是同一套包，进得了服就能收发。 */
public final class NeoForgePlatformNetwork implements PlatformNetwork {

    @Override
    public void sendToPlayer(ServerPlayer player, Object packet) {
        PacketDistributor.sendToPlayer(player, (CustomPacketPayload) packet);
    }

    @Override
    public void sendToServer(Object packet) {
        PacketDistributor.sendToServer((CustomPacketPayload) packet);
    }

    @Override
    public boolean canSendToServer() {
        return true;
    }
}
