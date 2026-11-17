package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;

@Mixin(value = Mob.class, priority = 100)
public abstract class MobTraceMixin {

    @Inject(method = "doHurtTarget", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceAttackStart(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.attackStart(target);
        }
    }

    @ModifyArg(method = "doHurtTarget", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            index = 1, require = 0)
    private float battlecorrection$traceAttackDamage(float amount) {
        if (DamageTracer.active) {
            DamageTracer.mobAttack((Mob) (Object) this, amount);
        }
        return amount;
    }
}
