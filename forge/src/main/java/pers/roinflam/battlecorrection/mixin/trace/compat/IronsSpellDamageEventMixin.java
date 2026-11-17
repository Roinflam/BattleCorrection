package pers.roinflam.battlecorrection.mixin.trace.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.compat.IronsTrace;

@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.api.events.SpellDamageEvent", remap = false)
public abstract class IronsSpellDamageEventMixin {

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void battlecorrection$created(CallbackInfo ci) {
        if (DamageTracer.active) {
            IronsTrace.eventCreated(this);
        }
    }

    @Inject(method = "setAmount", at = @At("HEAD"), require = 0)
    private void battlecorrection$set(float value, CallbackInfo ci) {
        if (DamageTracer.active) {
            IronsTrace.eventSet(this, value);
        }
    }
}
