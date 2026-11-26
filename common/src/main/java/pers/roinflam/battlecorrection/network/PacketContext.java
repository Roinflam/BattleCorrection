package pers.roinflam.battlecorrection.network;

import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;

/**
 * 包处理要的那点上下文，由平台的网络层在主线程建好传进来。
 *
 * @param toServer       客户端发往服务端的包
 * @param sender         发包的玩家（只有发往服务端的包才有）
 * @param registryAccess 收包这一端的注册表，解内层包时用
 */
public record PacketContext(boolean toServer, @Nullable ServerPlayer sender, RegistryAccess registryAccess) {
}
