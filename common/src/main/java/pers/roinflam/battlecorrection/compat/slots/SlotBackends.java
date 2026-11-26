package pers.roinflam.battlecorrection.compat.slots;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 当前生效的饰品栏后端。平台入口在通用初始化阶段看装了哪个库再 {@link #install}；没装库时一直是 {@link #NONE}。
 */
public final class SlotBackends {

    public static final SlotBackend NONE = new SlotBackend() {
        @Override
        public boolean present() {
            return false;
        }

        @Override
        public Collection<String> slotIds(boolean client) {
            return List.of();
        }

        @Override
        public Collection<String> playerSlotIds(boolean client) {
            return List.of();
        }

        @Override
        public String slotNameKey(String slotId) {
            return slotId;
        }

        @Override
        public Set<String> validSlots(ItemStack stack, boolean client) {
            return Set.of();
        }

        @Override
        public boolean hasInventory(Player player) {
            return false;
        }

        @Override
        public Map<String, Integer> slotCounts(Player player) {
            return Map.of();
        }

        @Override
        public Component setSlotCount(ServerPlayer player, String slotId, int count) {
            return Component.translatable("message.battlecorrection.slots.no_inventory").withStyle(ChatFormatting.RED);
        }
    };

    private static volatile SlotBackend current = NONE;
    // present() 在热路径上，单独存一份免得每次都走接口调用
    private static volatile boolean present;

    private SlotBackends() {
    }

    public static SlotBackend get() {
        return current;
    }

    public static boolean present() {
        return present;
    }

    public static synchronized void install(SlotBackend backend) {
        if (current != NONE) {
            throw new IllegalStateException("饰品栏后端已经装过了：" + current.getClass().getName());
        }
        current = Objects.requireNonNull(backend);
        present = backend.present();
    }
}
