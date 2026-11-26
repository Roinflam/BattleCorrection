package pers.roinflam.battlecorrection.fabric.mixin.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.compat.CurioMark;

/**
 * 只当饰品用的物品拿在手上、穿在身上不给属性（提示框里也就没有那一段），对应 Forge 上 LOWEST 档清空
 * {@code ItemAttributeModifierEvent}。
 * <p>
 * 不用 Fabric API 的 {@code ModifyItemAttributeModifiersCallback}：它只挂在「物品没有 AttributeModifiers NBT」那条分支上，
 * 用编辑器写过属性的物品（标记饰品的主要来源）不会触发。RETURN 在两条分支汇合之后，和 Forge 事件的位置一致。
 * 饰品栏后端收集物品自身属性时（{@link CurioMark#isCollectingItemModifiers()}）放行。
 * </p>
 */
@Mixin(ItemStack.class)
public abstract class FabricItemStackModifiersMixin {

    @Inject(method = "getAttributeModifiers", at = @At("RETURN"), cancellable = true)
    private void battlecorrection$clearCurioOnly(EquipmentSlot slot,
                                                 CallbackInfoReturnable<Multimap<Attribute, AttributeModifier>> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (CurioMark.isCurioOnly(self) && !CurioMark.isCollectingItemModifiers()) {
            cir.setReturnValue(ImmutableMultimap.of());
        }
    }
}
