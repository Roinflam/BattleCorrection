package pers.roinflam.battlecorrection.network.packet;

import pers.roinflam.battlecorrection.utils.Reference;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import pers.roinflam.battlecorrection.network.PacketContext;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import pers.roinflam.battlecorrection.editor.ItemEditorAccess;

import javax.annotation.Nonnull;
import pers.roinflam.battlecorrection.compat.slots.SlotBackends;

/**
 * 客户端 → 服务端：把自己某种饰品栏的数量设成指定值（编辑器"玩家饰品栏"页，测试用）
 * <p>
 * 校验和物品编辑一样：功能开关 → OP 且创造 → 装了 Curios → ID 合法。只能改自己的，改不了别人。
 * 真正的操作在当前的饰品栏后端（{@link SlotBackends}），没装饰品栏库时直接拒绝。
 */
public class SetCurioSlotsC2SPacket implements CustomPacketPayload {

    public static final Type<SetCurioSlotsC2SPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "set_curio_slots"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SetCurioSlotsC2SPacket> STREAM_CODEC =
            CustomPacketPayload.codec(SetCurioSlotsC2SPacket::encode, SetCurioSlotsC2SPacket::decode);

    private final String slotId;
    private final int amount;

    /**
     * @param slotId 饰品栏 ID
     * @param amount 目标数量（0 = 没有）
     */
    public SetCurioSlotsC2SPacket(@Nonnull String slotId, int amount) {
        this.slotId = slotId;
        this.amount = amount;
    }

    /**
     * 编码
     *
     * @param buf 缓冲
     */
    public void encode(@Nonnull FriendlyByteBuf buf) {
        buf.writeUtf(slotId, 64);
        buf.writeVarInt(amount);
    }

    /**
     * 解码
     *
     * @param buf 缓冲
     * @return 包
     */
    @Nonnull
    public static SetCurioSlotsC2SPacket decode(@Nonnull FriendlyByteBuf buf) {
        String slotId = buf.readUtf(64);
        int amount = buf.readVarInt();
        return new SetCurioSlotsC2SPacket(slotId, amount);
    }

    /**
     * 处理（服务端主线程）
     *
     * @param ctx 网络上下文
     */
    public void handle(@Nonnull PacketContext ctx) {
        ServerPlayer player = ctx.sender();
        if (player == null) {
            return;
        }
        if (!ItemEditorAccess.isEnabled()) {
            player.sendSystemMessage(ItemEditorAccess.disabledMessage());
            return;
        }
        if (!ItemEditorAccess.canUse(player)) {
            player.sendSystemMessage(ItemEditorAccess.noPermissionMessage());
            return;
        }
        if (!SlotBackends.present()) {
            player.sendSystemMessage(Component.translatable("message.battlecorrection.slots.no_curios")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        if (!SlotBackends.get().isValidSlotId(slotId)) {
            player.sendSystemMessage(Component.translatable("message.battlecorrection.slots.bad_id", slotId)
                    .withStyle(ChatFormatting.RED));
            return;
        }
        player.sendSystemMessage(SlotBackends.get().setSlotCount(player, slotId, amount));
    }

    @Nonnull
    @Override
    public Type<SetCurioSlotsC2SPacket> type() {
        return TYPE;
    }
}
