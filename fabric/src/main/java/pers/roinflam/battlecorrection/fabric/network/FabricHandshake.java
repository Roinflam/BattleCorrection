package pers.roinflam.battlecorrection.fabric.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import pers.roinflam.battlecorrection.fabric.mixin.network.ServerLoginPacketListenerAccessor;
import pers.roinflam.battlecorrection.network.ModNetwork;
import pers.roinflam.battlecorrection.utils.LogUtil;
import pers.roinflam.battlecorrection.utils.Reference;

/**
 * 进服时的版本握手（登录阶段）。
 * <p>
 * Forge 在登录时按通道登记的协议号自动核对，Fabric 没有这一步：没装本模组的客户端照样进得来，
 * 拦人的只有物品、效果注册表的同步。所以服务端在登录查询阶段往 {@link #CHANNEL} 发协议号，客户端回自己的，
 * 没听懂（没装本模组）或者对不上就断开。协议号就是 {@link ModNetwork#PROTOCOL_VERSION}，和 Forge 通道登记的是同一个。
 * 装了本模组的客户端进没装的服务端时服务端不发查询，照常放行。
 * </p>
 */
public final class FabricHandshake {

    public static final ResourceLocation CHANNEL = new ResourceLocation(Reference.MOD_ID, "handshake");

    public static final String PROTOCOL = ModNetwork.PROTOCOL_VERSION;

    // 协议号是几个字符的短串，读的时候卡上限，免得畸形包让服务端分配大缓冲
    private static final int MAX_PROTOCOL_LENGTH = 32;

    private FabricHandshake() {
    }

    /** 本端协议号写成的缓冲：服务端的查询和客户端的回包都用它。 */
    public static FriendlyByteBuf currentProtocol() {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUtf(PROTOCOL, MAX_PROTOCOL_LENGTH);
        return buf;
    }

    static void registerServer() {
        ServerLoginConnectionEvents.QUERY_START.register((handler, server, sender, synchronizer) -> {
            // 单人游戏的房主走内存连接，同一个进程，模组一定一样；局域网加入的照常核对
            if (((ServerLoginPacketListenerAccessor) handler).battlecorrection$getConnection().isMemoryConnection()) {
                return;
            }
            sender.sendPacket(CHANNEL, currentProtocol());
        });
        ServerLoginNetworking.registerGlobalReceiver(CHANNEL, (server, handler, understood, buf, synchronizer, responseSender) -> {
            Component reason = check(handler, understood, buf);
            if (reason != null) {
                // 在网络线程上直接断开，断开包还没发出去连接就关了，客户端只看到「连接中断」；
                // 放到服务端线程断开，并让登录等这一步做完
                synchronizer.waitFor(server.submit(() -> handler.disconnect(reason)));
            }
        });
    }

    /** 在网络线程上执行，只读回包、不碰服务器状态；返回 null 表示放行，否则是断开的原因。 */
    private static Component check(ServerLoginPacketListenerImpl handler, boolean understood, FriendlyByteBuf buf) {
        if (!understood) {
            LogUtil.info("拒绝连接：" + handler.getUserName() + " 的客户端没有安装战斗修正");
            return Component.literal(
                    "此服务器需要安装战斗修正（BattleCorrection）模组，请安装与服务器相同的版本后重新连接。\n"
                            + "This server requires the BattleCorrection mod. Install the same version as the server and reconnect.");
        }
        String client;
        try {
            client = buf.readUtf(MAX_PROTOCOL_LENGTH);
        } catch (RuntimeException e) {
            client = "?";
        }
        if (PROTOCOL.equals(client)) {
            return null;
        }
        LogUtil.info("拒绝连接：" + handler.getUserName() + " 的战斗修正网络协议为 " + client + "，服务器为 " + PROTOCOL);
        return Component.literal(
                "战斗修正（BattleCorrection）的版本与服务器不一致，请安装与服务器相同的版本。"
                        + "（网络协议：客户端 " + client + "，服务器 " + PROTOCOL + "）\n"
                        + "BattleCorrection version mismatch. Install the same version as the server. "
                        + "(network protocol: client " + client + ", server " + PROTOCOL + ")");
    }
}
