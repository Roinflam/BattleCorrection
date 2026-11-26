package pers.roinflam.battlecorrection.fabric.mixin.event;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Slime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.impl.LivingJumpEventImpl;

/** {@code Slime.jumpFromGround} 重写时不调 super，NeoForge 在它末尾另插了跳跃钩子（{@code hasImpulse = true} 之后）。 */
@Mixin(Slime.class)
public abstract class FabricSlimeJumpMixin {

    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void battlecorrection$slimeJump(CallbackInfo ci) {
        BattleBus.post(new LivingJumpEventImpl((LivingEntity) (Object) this));
    }
}
