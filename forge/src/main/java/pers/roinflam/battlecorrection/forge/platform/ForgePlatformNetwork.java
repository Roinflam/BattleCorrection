package pers.roinflam.battlecorrection.forge.platform;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import pers.roinflam.battlecorrection.forge.ForgeNetwork;
import pers.roinflam.battlecorrection.platform.PlatformNetwork;

/** 通道两端都要求同一协议版本，进得了服就能收发。 */
public final class ForgePlatformNetwork implements PlatformNetwork {

    @Override
    public void sendToPlayer(ServerPlayer player, Object packet) {
        ForgeNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    @Override
    public void sendToServer(Object packet) {
        ForgeNetwork.CHANNEL.sendToServer(packet);
    }

    @Override
    public boolean canSendToServer() {
        return true;
    }
}
