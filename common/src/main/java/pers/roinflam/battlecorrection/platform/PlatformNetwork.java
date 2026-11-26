package pers.roinflam.battlecorrection.platform;

import net.minecraft.server.level.ServerPlayer;

/** 自定义包的收发。包对象是 common 里定义的 payload，平台模块负责注册和编解码。 */
public interface PlatformNetwork {

    void sendToPlayer(ServerPlayer player, Object packet);

    /** 只在客户端调用。 */
    void sendToServer(Object packet);

    /** 客户端：当前连着的服务端装了本模组、能收本模组的包。服务端没装时功能入口给提示，不发包。 */
    boolean canSendToServer();
}
