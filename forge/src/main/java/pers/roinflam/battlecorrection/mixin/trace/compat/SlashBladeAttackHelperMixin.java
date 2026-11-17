package pers.roinflam.battlecorrection.mixin.trace.compat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.compat.SlashBladeTrace;

/**
 * 拔刀剑普通斩 / 斩击类 SA 算完伤害的那一刻，紧接着就是 target.hurt
 */
@Pseudo
@Mixin(targets = "mods.flammpfeil.slashblade.util.AttackHelper", remap = false)
public abstract class SlashBladeAttackHelperMixin {

    @Inject(method = "calculateTotalDamage", at = @At("RETURN"), require = 0)
    private static void battlecorrection$trace(LivingEntity attacker, Entity target, float comboRatio, boolean critical,
                                               CallbackInfoReturnable<Double> cir) {
        if (DamageTracer.active) {
            SlashBladeTrace.melee(attacker, target, comboRatio, cir.getReturnValueD());
        }
    }
}
