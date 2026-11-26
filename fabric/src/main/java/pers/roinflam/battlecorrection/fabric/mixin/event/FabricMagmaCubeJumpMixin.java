package pers.roinflam.battlecorrection.fabric.mixin.event;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.MagmaCube;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.impl.LivingJumpEventImpl;

/** {@code MagmaCube.jumpFromGround} 又重写了一遍、不调 {@code Slime} 那份，Forge 1.20.1 在末尾（{@code hasImpulse = true} 之后）插了钩子。 */
@Mixin(MagmaCube.class)
public abstract class FabricMagmaCubeJumpMixin {

    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void battlecorrection$magmaCubeJump(CallbackInfo ci) {
        BattleBus.post(new LivingJumpEventImpl((LivingEntity) (Object) this));
    }
}
