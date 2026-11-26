package pers.roinflam.battlecorrection.fabric.mixin.trinkets;

import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.Trinket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.fabric.compat.trinkets.TrinketsMarks;

import java.util.Set;

@Pseudo
@Mixin(targets = "dev.emi.trinkets.api.TrinketsApi")
public abstract class TrinketsApiMixin {

    /**
     * 别的模组加的槽位没有本模组的追加 JSON，谓词挂不上去，在这里统一放行。
     * 只认这一格的校验集合（TrinketSlot.canInsert 传进来的就是这个对象），快速移动、提示框那两组谓词不动。
     */
    @Inject(method = "evaluatePredicateSet", at = @At("HEAD"), cancellable = true, require = 0)
    private static void battlecorrection$allowMarked(Set<ResourceLocation> set, ItemStack stack, SlotReference ref,
                                                     LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (ref != null && set == ref.inventory().getSlotType().getValidatorPredicates() && TrinketsMarks.allows(stack, ref)) {
            cir.setReturnValue(true);
        }
    }

    /** 3.7.2 取饰品属性的地方都先经过这里，换成包装后在 getModifiers 里追加，见 AppendingTrinket。 */
    @Inject(method = "getTrinket", at = @At("RETURN"), cancellable = true, require = 0)
    private static void battlecorrection$wrap(Item item, CallbackInfoReturnable<Trinket> cir) {
        cir.setReturnValue(TrinketsMarks.wrap(cir.getReturnValue()));
    }
}
