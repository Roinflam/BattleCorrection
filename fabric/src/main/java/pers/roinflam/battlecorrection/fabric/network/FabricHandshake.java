package pers.roinflam.battlecorrection.fabric.network;

import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ConfigurationTask;
import pers.roinflam.battlecorrection.network.ModNetwork;
import pers.roinflam.battlecorrection.utils.Reference;

import java.util.function.Consumer;

/**
 * 进服时的版本握手（配置阶段）。NeoForge 按包登记的协议号自动核对，Fabric 没有这一步：
 * 没装本模组的客户端照样进得来，属性、物品注册表同步之外再没有拦截，所以自己核一次。
 * 协议号就是 {@link ModNetwork#PROTOCOL_VERSION}，和 NeoForge 上登记的是同一个。
 */
public final class FabricHandshake {

    private FabricHandshake() {
    }

    /** 服务端发给客户端：服务端的协议号。 */
    public record Hello(String protocol) implements CustomPacketPayload {

        public static final Type<Hello> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "handshake"));

        public static final StreamCodec<ByteBuf, Hello> STREAM_CODEC =
                ByteBufCodecs.STRING_UTF8.map(Hello::new, Hello::protocol);

        public static Hello current() {
            return new Hello(ModNetwork.PROTOCOL_VERSION);
        }

        @Override
        public Type<Hello> type() {
            return TYPE;
        }
    }

    /** 客户端回给服务端：客户端的协议号。 */
    public record Reply(String protocol) implements CustomPacketPayload {

        public static final Type<Reply> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "handshake_reply"));

        public static final StreamCodec<ByteBuf, Reply> STREAM_CODEC =
                ByteBufCodecs.STRING_UTF8.map(Reply::new, Reply::protocol);

        public static Reply current() {
            return new Reply(ModNetwork.PROTOCOL_VERSION);
        }

        public boolean matchesCurrent() {
            return ModNetwork.PROTOCOL_VERSION.equals(protocol);
        }

        @Override
        public Type<Reply> type() {
            return TYPE;
        }
    }

    /** 配置阶段的服务端任务：开始时发 {@link Hello}，收到协议号一致的 {@link Reply} 才完成，没完成前客户端进不了世界。 */
    public record Task() implements ConfigurationTask {

        public static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type(Reference.MOD_ID + ":handshake");

        @Override
        public void start(Consumer<Packet<?>> sender) {
            sender.accept(ServerConfigurationNetworking.createS2CPacket(Hello.current()));
        }

        @Override
        public ConfigurationTask.Type type() {
            return TYPE;
        }
    }
}
