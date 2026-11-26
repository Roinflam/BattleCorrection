package pers.roinflam.battlecorrection.fabric.mixin.item;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.compat.CurioMark;

import java.util.function.BiConsumer;

/**
 * 只当饰品用的物品拿在手上、穿在身上不给物品自己的属性（提示框里也就没有那一段），对应 NeoForge 上
 * LOWEST 档清空 {@code ItemAttributeModifierEvent}。附魔给的属性照留：NeoForge 的事件本来也碰不到附魔那份。
 * 饰品栏后端收集物品自身属性时（{@link CurioMark#isCollectingItemModifiers()}）放行。
 */
@Mixin(ItemStack.class)
public abstract class FabricItemStackModifiersMixin {

    @Inject(method = "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V",
            at = @At("HEAD"), cancellable = true)
    private void battlecorrection$clearBySlot(EquipmentSlot slot, BiConsumer<Holder<Attribute>, AttributeModifier> action,
                                              CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (CurioMark.isCurioOnly(self) && !CurioMark.isCollectingItemModifiers()) {
            EnchantmentHelper.forEachModifier(self, slot, action);
            ci.cancel();
        }
    }

    @Inject(method = "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlotGroup;Ljava/util/function/BiConsumer;)V",
            at = @At("HEAD"), cancellable = true)
    private void battlecorrection$clearByGroup(EquipmentSlotGroup group, BiConsumer<Holder<Attribute>, AttributeModifier> action,
                                               CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (CurioMark.isCurioOnly(self) && !CurioMark.isCollectingItemModifiers()) {
            EnchantmentHelper.forEachModifier(self, group, action);
            ci.cancel();
        }
    }
}
