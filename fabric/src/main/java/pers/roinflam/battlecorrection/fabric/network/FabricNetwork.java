package pers.roinflam.battlecorrection.fabric.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import pers.roinflam.battlecorrection.network.PacketContext;
import pers.roinflam.battlecorrection.network.packet.ChunkedC2SPacket;
import pers.roinflam.battlecorrection.network.packet.ChunkedS2CPacket;
import pers.roinflam.battlecorrection.network.packet.OpenItemEditorS2CPacket;
import pers.roinflam.battlecorrection.network.packet.RequestNbtEditC2SPacket;
import pers.roinflam.battlecorrection.network.packet.SetCurioSlotsC2SPacket;
import pers.roinflam.battlecorrection.utils.LogUtil;
import pers.roinflam.battlecorrection.utils.Reference;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Fabric 上的网络登记：每种包一个频道 {@code battlecorrection:<名字>}，包体就是包类自己的编码，不像 Forge 的
 * {@code battlecorrection:main} 那样在前面加编号。和 Forge 一样是除伤害追踪外的 5 种，分片的三种内层包不登记
 * （见 {@code ChunkedPacket}）。服务端的收包处理器和握手在这里挂，客户端的由客户端入口照 {@link #TO_CLIENT} 挂。
 * 版本核对不走这些频道，见 {@link FabricHandshake}。
 */
public final class FabricNetwork {

    public record Entry<T>(String name, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder,
                           Function<FriendlyByteBuf, T> decoder, BiConsumer<T, PacketContext> handler) {

        public ResourceLocation id() {
            return new ResourceLocation(Reference.MOD_ID, name);
        }
    }

    public static final List<Entry<?>> TO_CLIENT = List.of(
            new Entry<>("open_item_editor", OpenItemEditorS2CPacket.class, OpenItemEditorS2CPacket::encode,
                    OpenItemEditorS2CPacket::decode, OpenItemEditorS2CPacket::handle),
            new Entry<>("chunked_to_client", ChunkedS2CPacket.class, ChunkedS2CPacket::encode,
                    ChunkedS2CPacket::decode, ChunkedS2CPacket::handle));

    public static final List<Entry<?>> TO_SERVER = List.of(
            new Entry<>("set_curio_slots", SetCurioSlotsC2SPacket.class, SetCurioSlotsC2SPacket::encode,
                    SetCurioSlotsC2SPacket::decode, SetCurioSlotsC2SPacket::handle),
            new Entry<>("request_nbt_edit", RequestNbtEditC2SPacket.class, RequestNbtEditC2SPacket::encode,
                    RequestNbtEditC2SPacket::decode, RequestNbtEditC2SPacket::handle),
            new Entry<>("chunked_to_server", ChunkedC2SPacket.class, ChunkedC2SPacket::encode,
                    ChunkedC2SPacket::decode, ChunkedC2SPacket::handle));

    private static volatile Map<Class<?>, Entry<?>> byType = Map.of();

    private FabricNetwork() {
    }

    public static synchronized void register() {
        if (!byType.isEmpty()) {
            throw new IllegalStateException("网络包已经登记过了");
        }
        Map<Class<?>, Entry<?>> map = new HashMap<>();
        for (Entry<?> entry : TO_CLIENT) {
            map.put(entry.type(), entry);
        }
        for (Entry<?> entry : TO_SERVER) {
            map.put(entry.type(), entry);
            serverReceiver(entry);
        }
        byType = Map.copyOf(map);
        FabricHandshake.registerServer();

        LogUtil.info("网络包登记完成，共 " + map.size() + " 种；已启用 Fabric 版本握手（协议 " + FabricHandshake.PROTOCOL + "）");
    }

    // 处理器在网络线程上被调：包体在这里解完（回调返回后缓冲区就释放），处理转到服务端主线程，同 Forge 的 consumerMainThread
    private static <T> void serverReceiver(Entry<T> entry) {
        ServerPlayNetworking.registerGlobalReceiver(entry.id(), (server, player, handler, buf, responseSender) -> {
            T packet = entry.decoder().apply(buf);
            server.execute(() -> entry.handler().accept(packet, new PacketContext(true, player)));
        });
    }

    public static ResourceLocation channelOf(Class<?> packetType) {
        return lookup(packetType).id();
    }

    public static FriendlyByteBuf encode(Object packet) {
        return encode(lookup(packet.getClass()), packet);
    }

    private static <T> FriendlyByteBuf encode(Entry<T> entry, Object packet) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        entry.encoder().accept(entry.type().cast(packet), buf);
        return buf;
    }

    private static Entry<?> lookup(Class<?> type) {
        Entry<?> entry = byType.get(type);
        if (entry == null) {
            throw new IllegalArgumentException("没有登记过的包：" + type.getName());
        }
        return entry;
    }
}
