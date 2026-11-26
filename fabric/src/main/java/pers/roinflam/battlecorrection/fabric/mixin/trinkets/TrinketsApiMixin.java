package pers.roinflam.battlecorrection.fabric.mixin.trinkets;

import dev.emi.trinkets.api.SlotReference;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.fabric.compat.trinkets.TrinketsMarks;

import java.util.Set;

/**
 * 别的模组加的槽位没有本模组的追加 JSON，谓词挂不上去，在这里统一放行。
 * 只认这一格的校验集合（TrinketSlot.canInsert 传进来的就是这个对象），快速移动、提示框那两组谓词不动。
 */
@Pseudo
@Mixin(targets = "dev.emi.trinkets.api.TrinketsApi")
public abstract class TrinketsApiMixin {

    @Inject(method = "evaluatePredicateSet", at = @At("HEAD"), cancellable = true, require = 0)
    private static void battlecorrection$allowMarked(Set<ResourceLocation> set, ItemStack stack, SlotReference ref,
                                                     LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (ref != null && set == ref.inventory().getSlotType().getValidatorPredicates() && TrinketsMarks.allows(stack, ref)) {
            cir.setReturnValue(true);
        }
    }
}
