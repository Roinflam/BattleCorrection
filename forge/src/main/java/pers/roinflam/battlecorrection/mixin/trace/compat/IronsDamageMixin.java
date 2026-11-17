package pers.roinflam.battlecorrection.mixin.trace.compat;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.compat.IronsTrace;

@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.damage.DamageSources", remap = false)
public abstract class IronsDamageMixin {

    @Inject(method = "applyDamage", at = @At("HEAD"), require = 0)
    private static void battlecorrection$apply(Entity target, float base, DamageSource src, CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            IronsTrace.applyHead(target, base, src);
        }
    }
}
