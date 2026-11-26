package pers.roinflam.battlecorrection.forge.platform;

import net.minecraft.server.level.ServerPlayer;
import pers.roinflam.battlecorrection.network.ModNetwork;
import pers.roinflam.battlecorrection.platform.PlatformNetwork;

/** 通道两端都要求同一协议版本，进得了服就能收发。 */
public final class ForgePlatformNetwork implements PlatformNetwork {

    @Override
    public void sendToPlayer(ServerPlayer player, Object packet) {
        ModNetwork.sendToPlayer(player, packet);
    }

    @Override
    public void sendToServer(Object packet) {
        ModNetwork.sendToServer(packet);
    }

    @Override
    public boolean canSendToServer() {
        return true;
    }
}
