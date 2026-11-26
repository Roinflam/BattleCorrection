package pers.roinflam.battlecorrection.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import pers.roinflam.battlecorrection.platform.Services;

import javax.annotation.Nonnull;

/**
 * 本模组的网络包
 * <p>
 * 每种包是一个 {@link CustomPacketPayload}，带自己的类型 ID 和编解码器，定义和处理逻辑都在本模组的代码里；
 * 登记和收发由平台的网络层做（NeoForge 在 {@code RegisterPayloadHandlersEvent} 里登记），处理方法在主线程跑。
 * 协议版本号两端必须一致，不一致进服时直接断开，改了包的字段就把版本号加一，免得新旧版本互相解析出乱数据。
 * <p>
 * 目前只有物品编辑器用：服务端 → 客户端"打开编辑器"，客户端 → 服务端"保存修改"、"设置自己的饰品栏数量"。
 * 保存物品 / 保存 NBT / 打开 NBT 编辑器这三种包不直接登记：它们的内层编解码只给分片层用。
 * 直接登记的话，任何玩家都能绕开分片层的权限和体积检查，凭一个声明了超大数组长度的小包让服务端分配巨额内存。
 */
public final class ModNetwork {

    /**
     * 协议版本，包格式变化时递增（7：1.21.1 起物品按数据组件格式传）
     */
    public static final String PROTOCOL_VERSION = "7";

    private ModNetwork() {
    }

    /**
     * 发给指定玩家（服务端调用）
     *
     * @param player 玩家
     * @param packet 包
     */
    public static void sendToPlayer(@Nonnull ServerPlayer player, @Nonnull CustomPacketPayload packet) {
        Services.network().sendToPlayer(player, packet);
    }

    /**
     * 发给服务端（客户端调用）
     *
     * @param packet 包
     */
    public static void sendToServer(@Nonnull CustomPacketPayload packet) {
        Services.network().sendToServer(packet);
    }
}
