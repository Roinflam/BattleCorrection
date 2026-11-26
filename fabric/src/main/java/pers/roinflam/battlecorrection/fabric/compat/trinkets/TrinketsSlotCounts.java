package pers.roinflam.battlecorrection.fabric.compat.trinkets;

import dev.emi.trinkets.TrinketPlayerScreenHandler;
import dev.emi.trinkets.api.TrinketInventory;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.compat.CurioMark;
import pers.roinflam.battlecorrection.compat.slots.SlotBackend;
import pers.roinflam.battlecorrection.utils.LogUtil;
import pers.roinflam.battlecorrection.utils.Reference;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 改玩家某种饰品栏的格子数（编辑器的玩家饰品栏页、测试用）。
 * <p>
 * 用一条本模组专用 id 的持久修饰符把格子数调到目标值，Trinkets 自己存档、重生时整份复制，不用像 Curios 那样登录后再补。
 * Trinkets 只能给数据包已经分配给玩家的槽位类型加减格子，没分配的类型给出提示。
 */
final class TrinketsSlotCounts {

    static final String MODIFIER_NAME = Reference.MOD_ID + ":slot_count";
    static final UUID MODIFIER_ID = UUID.nameUUIDFromBytes(MODIFIER_NAME.getBytes(StandardCharsets.UTF_8));

    private record Pending(ServerPlayer player, String slotId, int target, int scheduledTick) {
    }

    // 只在服务端主线程读写
    private static final List<Pending> PENDING = new ArrayList<>();

    private TrinketsSlotCounts() {
    }

    static Component set(ServerPlayer player, String slotId, int amount) {
        int target = Mth.clamp(amount, 0, SlotBackend.MAX_SLOTS);
        Map<String, Map<String, TrinketInventory>> inventories = TrinketsAccess.inventories(player);
        if (inventories == null || inventories.values().stream().allMatch(Map::isEmpty)) {
            return Component.translatable("message.battlecorrection.slots.trinkets.no_inventory").withStyle(ChatFormatting.RED);
        }
        TrinketInventory inventory = find(inventories, slotId);
        if (inventory == null) {
            return Component.translatable("message.battlecorrection.slots.trinkets.not_assigned", CurioMark.slotName(slotId))
                    .withStyle(ChatFormatting.RED);
        }

        int before = inventory.getContainerSize();
        PENDING.removeIf(p -> p.player() == player && p.slotId().equals(slotId));
        if (returnExcess(player, inventory, target)) {
            // Trinkets 缩格子时直接丢掉多出来的那几格，不会对它们做卸下，属性会留在身上。
            // 先把物品退回背包，等 Trinkets 下一刻按"格子变空"正常卸下，再改格子数。
            PENDING.add(new Pending(player, slotId, target, player.server.getTickCount()));
        } else {
            apply(player, inventory, target);
        }
        LogUtil.info(String.format("%s 把自己的饰品栏 %s 数量从 %d 改为 %d", player.getName().getString(), slotId, before, target));
        return Component.translatable("message.battlecorrection.slots.set", CurioMark.slotName(slotId), target)
                .withStyle(ChatFormatting.GREEN);
    }

    static void tick(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        int now = server.getTickCount();
        Iterator<Pending> iterator = PENDING.iterator();
        List<Pending> again = new ArrayList<>();
        while (iterator.hasNext()) {
            Pending pending = iterator.next();
            // 要等过完一整刻，保证玩家那一刻的 Trinkets 比较已经跑过
            if (pending.scheduledTick() >= now) {
                continue;
            }
            iterator.remove();
            if (pending.player().isRemoved()) {
                continue;
            }
            Map<String, Map<String, TrinketInventory>> inventories = TrinketsAccess.inventories(pending.player());
            TrinketInventory inventory = inventories == null ? null : find(inventories, pending.slotId());
            if (inventory == null) {
                continue;
            }
            if (returnExcess(pending.player(), inventory, pending.target())) {
                again.add(new Pending(pending.player(), pending.slotId(), pending.target(), now));
            } else {
                apply(pending.player(), inventory, pending.target());
            }
        }
        PENDING.addAll(again);
    }

    private static TrinketInventory find(Map<String, Map<String, TrinketInventory>> inventories, String slotId) {
        int slash = slotId.indexOf('/');
        if (slash <= 0) {
            return null;
        }
        Map<String, TrinketInventory> group = inventories.get(slotId.substring(0, slash));
        return group == null ? null : group.get(slotId.substring(slash + 1));
    }

    /** 把会被缩掉的格子里的物品退回背包（放不下的掉在脚下），返回有没有退过 */
    private static boolean returnExcess(ServerPlayer player, TrinketInventory inventory, int target) {
        boolean moved = false;
        for (int i = target; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
                inventory.setItem(i, ItemStack.EMPTY);
                player.getInventory().placeItemBackInInventory(stack);
                moved = true;
            }
        }
        return moved;
    }

    private static void apply(ServerPlayer player, TrinketInventory inventory, int target) {
        applyModifier(inventory, target);
        // Trinkets 要到玩家自己那一刻的 tick 才重建背包界面里的饰品格，而 ServerPlayer.tick 里的 broadcastChanges 在它前面：
        // 缩了格子以后旧格子按原下标去读，越界把服务端整个崩掉。这里改完马上重建。
        if (player.inventoryMenu instanceof TrinketPlayerScreenHandler handler) {
            handler.trinkets$updateTrinketSlots(false);
        }
    }

    /**
     * 格子数 = (基础 + 加值合计 + 基础 × 乘基础合计) × 各乘总值，取整（TrinketInventory.update）。
     * 反解出本模组那条加值该是多少；别的模组的修饰符照算在内，所以它们以后变了格子数会跟着变，和 Curios 的 grow / shrink 一样。
     */
    private static void applyModifier(TrinketInventory inventory, int target) {
        inventory.removeModifier(MODIFIER_ID);
        double base = inventory.getSlotType().getAmount();
        double add = 0;
        double multiplyBase = 0;
        double multiplyTotal = 1;
        for (AttributeModifier modifier : inventory.getModifiers().values()) {
            switch (modifier.getOperation()) {
                case ADDITION -> add += modifier.getAmount();
                case MULTIPLY_BASE -> multiplyBase += modifier.getAmount();
                case MULTIPLY_TOTAL -> multiplyTotal *= modifier.getAmount();
            }
        }
        if (multiplyTotal <= 0) {
            return;
        }
        double needed = target / multiplyTotal - base - add - base * multiplyBase;
        if (multiplyTotal != 1) {
            // 乘出来会落在整数下面一点点，取整时少一格
            needed += 1.0E-6;
        }
        if (Math.abs(needed) > 1.0E-9) {
            inventory.addPersistentModifier(new AttributeModifier(MODIFIER_ID, MODIFIER_NAME, needed, AttributeModifier.Operation.ADDITION));
        }
    }
}
