package pers.roinflam.battlecorrection.fabric.compat.trinkets;

import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import dev.emi.trinkets.TrinketModifiers;
import dev.emi.trinkets.api.event.TrinketUnequipCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.compat.slots.SlotReapply;
import pers.roinflam.battlecorrection.compat.slots.SlotBackends;
import pers.roinflam.battlecorrection.utils.LogUtil;
import pers.roinflam.battlecorrection.utils.Reference;

/**
 * Trinkets 联动的入口。主入口在装了 Trinkets 时按类名反射调 {@link #init()}，所以这个包里的类
 * 只在 Trinkets 存在时才会被加载。客户端和专用服都会调。
 */
public final class TrinketsIntegration {

    /** 槽位 JSON 里引用的谓词 id，见 data/trinkets/slots 下的 12 个追加文件 */
    public static final ResourceLocation MARK_PREDICATE = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "mark");

    private TrinketsIntegration() {
    }

    public static void init() {
        // 只给 TRUE 或 DEFAULT：Trinkets 按 HashSet 的顺序取第一个非 DEFAULT 的结果，返回 FALSE 会挡掉别的谓词
        TrinketsApi.registerTrinketPredicate(MARK_PREDICATE,
                (stack, ref, entity) -> TrinketsMarks.allows(stack, ref) ? TriState.TRUE : TriState.DEFAULT);
        SlotBackends.install(new TrinketsBackend());
        UseItemCallback.EVENT.register(TrinketsEquip::onUseItem);
        ServerTickEvents.END_SERVER_TICK.register(TrinketsSlotCounts::tick);
        TrinketUnequipCallback.EVENT.register((stack, ref, entity) -> SlotReapply.removed(entity, stack));
        ServerTickEvents.END_SERVER_TICK.register(server -> SlotReapply.flush(TrinketsIntegration::restore));
        LogUtil.info("检测到 Trinkets，已启用饰品栏联动");
    }

    private static void restore(LivingEntity entity) {
        var groups = TrinketsAccess.inventories(entity);
        if (groups == null) {
            return;
        }
        for (var group : groups.values()) {
            for (TrinketInventory inventory : group.values()) {
                for (int i = 0; i < inventory.getContainerSize(); i++) {
                    ItemStack stack = inventory.getItem(i);
                    if (stack.isEmpty()) {
                        continue;
                    }
                    SlotReference ref = new SlotReference(inventory, i);
                    TrinketModifiers.get(stack, ref, entity).forEach(
                            (attribute, modifier) -> SlotReapply.restore(entity, attribute, modifier));
                }
            }
        }
    }
}
