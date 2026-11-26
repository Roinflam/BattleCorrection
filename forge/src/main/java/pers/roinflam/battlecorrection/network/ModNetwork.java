package pers.roinflam.battlecorrection.network;

import net.minecraft.server.level.ServerPlayer;
import pers.roinflam.battlecorrection.platform.Services;

import javax.annotation.Nonnull;

/**
 * 本模组的网络包
 * <p>
 * 包的定义、编解码和处理逻辑都在各个包类里；注册和收发由平台的网络层做（Forge 是 SimpleChannel，
 * 见 {@code forge.ForgeNetwork}），处理方法在主线程跑。
 * 协议版本号两端必须一致，改了包的字段就把版本号加一，免得新旧版本互相解析出乱数据。
 * <p>
 * 物品编辑器：服务端 → 客户端"打开编辑器"，客户端 → 服务端"保存修改"、"设置自己的饰品栏数量"。
 * 伤害追踪：服务端 → 客户端的流水和追踪状态（只有 Forge 版有）。
 */
public final class ModNetwork {

    /**
     * 协议版本，包格式变化时递增
     */
    public static final String PROTOCOL_VERSION = "10";

    private ModNetwork() {
    }

    /**
     * 发给指定玩家（服务端调用）
     *
     * @param player 玩家
     * @param packet 包
     */
    public static void sendToPlayer(@Nonnull ServerPlayer player, @Nonnull Object packet) {
        Services.network().sendToPlayer(player, packet);
    }

    /**
     * 发给服务端（客户端调用）
     *
     * @param packet 包
     */
    public static void sendToServer(@Nonnull Object packet) {
        Services.network().sendToServer(packet);
    }
}
