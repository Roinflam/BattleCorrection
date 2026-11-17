package pers.roinflam.battlecorrection.mixin.trace.compat;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.compat.IronsTrace;

@Pseudo
@Mixin(targets = "io.redspace.ironsspellbooks.api.spells.AbstractSpell", remap = false)
public abstract class IronsSpellMixin {

    @Inject(method = "getSpellPower", at = @At("RETURN"), require = 0)
    private void battlecorrection$power(int level, Entity caster, CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            IronsTrace.power(this, level, caster, cir.getReturnValueF());
        }
    }
}
