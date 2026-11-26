package pers.roinflam.battlecorrection.fabric.mixin.event;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.camel.Camel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.impl.LivingJumpEventImpl;

/** 骆驼冲刺：{@code Camel.executeRidersJump} 不调 super，NeoForge 在末尾（{@code hasImpulse = true} 之后）插了钩子。 */
@Mixin(Camel.class)
public abstract class FabricCamelJumpMixin {

    @Inject(method = "executeRidersJump", at = @At("TAIL"))
    private void battlecorrection$camelJump(CallbackInfo ci) {
        BattleBus.post(new LivingJumpEventImpl((LivingEntity) (Object) this));
    }
}
