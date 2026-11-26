package pers.roinflam.battlecorrection.fabric.mixin.trinkets;

import com.google.common.collect.Multimap;
import dev.emi.trinkets.api.SlotReference;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.fabric.compat.trinkets.TrinketsMarks;

/**
 * Trinkets 在戴上、摘下、读档清理、提示框和 trinkets:relevant 谓词里都经这个方法取饰品属性，在这一处追加就全覆盖。
 * 摘下时它会重新算一遍再移除，所以追加的内容只能由物品和格子决定。
 * 另一个 5 参数的重载 Trinkets 自己不调，不管。
 */
@Pseudo
@Mixin(targets = "dev.emi.trinkets.TrinketModifiers")
public abstract class TrinketModifiersMixin {

    @Inject(method = "get(Lnet/minecraft/world/item/ItemStack;Ldev/emi/trinkets/api/SlotReference;Lnet/minecraft/world/entity/LivingEntity;)Lcom/google/common/collect/Multimap;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private static void battlecorrection$append(ItemStack stack, SlotReference slot, LivingEntity entity,
                                                CallbackInfoReturnable<Multimap<Holder<Attribute>, AttributeModifier>> cir) {
        cir.setReturnValue(TrinketsMarks.appendModifiers(stack, slot, cir.getReturnValue()));
    }
}
