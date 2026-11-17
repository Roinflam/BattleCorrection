package pers.roinflam.battlecorrection.mixin.trace.compat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.compat.TaczTrace;

@Pseudo
@Mixin(targets = "com.tacz.guns.entity.EntityKineticBullet", remap = false)
public abstract class TaczBulletMixin {

    @Inject(method = "getDamage", at = @At("RETURN"), require = 0)
    private void battlecorrection$damage(Vec3 hit, CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            TaczTrace.damageAt((Entity) (Object) this, hit, cir.getReturnValueF());
        }
    }
}
