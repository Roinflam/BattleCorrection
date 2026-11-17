package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;

/**
 * 两个伤害事件返回时的第二个检查点，排在别的模组改返回值的 mixin 之后（原因同 LivingEntityTraceLateMixin）
 */
@Mixin(value = ForgeHooks.class, priority = 5000, remap = false)
public abstract class ForgeHooksTraceLateMixin {

    @Inject(method = "onLivingHurt", at = @At("RETURN"), require = 0)
    private static void battlecorrection$traceHurtLate(LivingEntity entity, DamageSource src, float amount,
                                                       CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.hurtEventLate(entity, cir.getReturnValueF());
        }
    }

    @Inject(method = "onLivingDamage", at = @At("RETURN"), require = 0)
    private static void battlecorrection$traceDamageLate(LivingEntity entity, DamageSource src, float amount,
                                                         CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.damageEventLate(entity, cir.getReturnValueF());
        }
    }
}
