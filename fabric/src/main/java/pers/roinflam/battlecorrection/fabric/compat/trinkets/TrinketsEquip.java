package pers.roinflam.battlecorrection.fabric.compat.trinkets;

import dev.emi.trinkets.TrinketSlot;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import pers.roinflam.battlecorrection.compat.CurioMark;
import pers.roinflam.battlecorrection.config.ConfigAttribute;
import pers.roinflam.battlecorrection.utils.LogUtil;

import java.util.Map;

/**
 * 手持带标记的物品右键，优先放进饰品栏（和 Curios 版的 CurioMarkEvents#onRightClickItem 同一套规则）：
 * 先找空的可放格子，都满了就和第一个能取下的格子交换（手上只有 1 个时才换）。
 * 标记过的防具找不到格子时直接拦下：它已经不能穿进盔甲栏，再走原版穿戴只会和主手互换。
 * <p>
 * Trinkets 自己的右键只接管注册成饰品的物品，标记物品不归它管，不会冲突。
 * 客户端只判断要不要拦，真正移动物品在服务端做，结果由 Trinkets 同步回来。
 */
final class TrinketsEquip {

    private record Target(TrinketInventory inventory, int index, boolean swap) {
    }

    private TrinketsEquip() {
    }

    static InteractionResultHolder<ItemStack> onUseItem(Player player, Level level, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        // UseItemCallback 在旁观模式判断之前触发
        if (held.isEmpty() || player.isSpectator() || !CurioMark.isMarked(held) || !ConfigAttribute.CURIO_MARK_ENABLED.get()) {
            return InteractionResultHolder.pass(held);
        }
        Map<String, Map<String, TrinketInventory>> inventories = TrinketsAccess.inventories(player);
        if (inventories == null) {
            return InteractionResultHolder.pass(held);
        }

        Target target = findTarget(inventories, player, held);
        if (target == null) {
            return CurioMark.isArmorType(held) ? InteractionResultHolder.fail(held) : InteractionResultHolder.pass(held);
        }
        boolean client = level.isClientSide();
        if (!client) {
            equip(player, hand, held, target);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), client);
    }

    private static Target findTarget(Map<String, Map<String, TrinketInventory>> inventories, Player player, ItemStack held) {
        Target swapTarget = null;
        for (Map<String, TrinketInventory> group : inventories.values()) {
            for (TrinketInventory inventory : group.values()) {
                for (int i = 0; i < inventory.getContainerSize(); i++) {
                    SlotReference ref = new SlotReference(inventory, i);
                    if (!TrinketSlot.canInsert(held, ref, player)) {
                        continue;
                    }
                    ItemStack present = inventory.getItem(i);
                    if (present.isEmpty()) {
                        return new Target(inventory, i, false);
                    }
                    if (swapTarget == null && held.getCount() == 1
                            && TrinketsApi.getTrinket(present.getItem()).canUnequip(present, ref, player)) {
                        swapTarget = new Target(inventory, i, true);
                    }
                }
            }
        }
        return swapTarget;
    }

    private static void equip(Player player, InteractionHand hand, ItemStack held, Target target) {
        ItemStack toEquip = held.copyWithCount(1);
        if (target.swap()) {
            ItemStack previous = target.inventory().getItem(target.index()).copy();
            target.inventory().setItem(target.index(), toEquip);
            player.setItemInHand(hand, previous);
        } else {
            target.inventory().setItem(target.index(), toEquip);
            // 创造模式不消耗，和 Curios 版一致
            if (!player.isCreative()) {
                held.shrink(1);
            }
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ARMOR_EQUIP_GENERIC, SoundSource.PLAYERS, 1.0F, 1.0F);

        if (LogUtil.isDetailed()) {
            LogUtil.debug(String.format("右键穿戴饰品 - 玩家: %s, 物品: %s, 饰品栏: %s#%d, 交换: %s",
                    player.getName().getString(), toEquip.getHoverName().getString(),
                    TrinketsMarks.slotId(target.inventory().getSlotType()), target.index(), target.swap()));
        }
    }
}
