package pers.roinflam.battlecorrection.forge.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.compat.slots.SlotBackend;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Curios 5（1.20.1）后端。只在装了 Curios 时由 {@link CuriosIntegration} 建出来。 */
public final class CuriosBackend implements SlotBackend {

    @Override
    public boolean present() {
        return true;
    }

    @Override
    public Collection<String> slotIds(boolean client) {
        return CuriosApi.getSlots(client).keySet();
    }

    @Override
    public Collection<String> playerSlotIds(boolean client) {
        return CuriosApi.getPlayerSlots(client).keySet();
    }

    @Override
    public String slotNameKey(String slotId) {
        // Curios 和添加饰品栏的模组都会提供 curios.identifier.<id> 的翻译
        return "curios.identifier." + slotId;
    }

    @Override
    public Set<String> validSlots(ItemStack stack, boolean client) {
        try {
            return CuriosApi.getItemStackSlots(stack, client).keySet();
        } catch (Exception e) {
            return Collections.emptySet();
        }
    }

    @Override
    public boolean hasInventory(Player player) {
        return CuriosApi.getCuriosInventory(player).isPresent();
    }

    @Override
    public Map<String, Integer> slotCounts(Player player) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        ICuriosItemHandler handler = CuriosApi.getCuriosInventory(player).resolve().orElse(null);
        if (handler == null) {
            return counts;
        }
        List<String> ids = new ArrayList<>(handler.getCurios().keySet());
        Collections.sort(ids);
        for (String id : ids) {
            ICurioStacksHandler stacks = handler.getCurios().get(id);
            counts.put(id, stacks == null ? 0 : stacks.getSlots());
        }
        return counts;
    }

    @Override
    public Component setSlotCount(ServerPlayer player, String slotId, int count) {
        return CurioSlotManager.setSlotCount(player, slotId, count);
    }
}
