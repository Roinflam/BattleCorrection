package pers.roinflam.battlecorrection.fabric.mixin.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.fabric.FabricAttributes;

/** 所有生物的属性表都从这里起步（玩家、怪物、别的模组的生物一样），见 {@link FabricAttributes}。 */
@Mixin(LivingEntity.class)
public abstract class FabricLivingAttributesMixin {

    @Inject(method = "createLivingAttributes", at = @At("RETURN"))
    private static void battlecorrection$addAttributes(CallbackInfoReturnable<AttributeSupplier.Builder> cir) {
        FabricAttributes.addTo(cir.getReturnValue());
    }
}
