package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;

/**
 * 护甲 / 魔法减伤返回时的第二个检查点。priority 调高让它排在别的模组的 RETURN 注入之后，
 * 别人在返回时改的值在这里就能对上是这一步改的。前面那个 priority 100 的探针负责算原版这一步，
 * 别人在 RETURN 处 cancel 时这里会被跳过，由下一个检查点兜底。
 */
@Mixin(value = LivingEntity.class, priority = 5000)
public abstract class LivingEntityTraceLateMixin {

    @Inject(method = "getDamageAfterArmorAbsorb", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceArmorLate(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.armorLate((LivingEntity) (Object) this, cir.getReturnValueF());
        }
    }

    @Inject(method = "getDamageAfterMagicAbsorb", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceMagicLate(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.magicLate((LivingEntity) (Object) this, cir.getReturnValueF());
        }
    }

    // 排在别的模组之后，饰品栏图腾这类在 RETURN 改返回值的也算进去
    @Inject(method = "checkTotemDeathProtection", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceTotemReturn(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.totemReturn((LivingEntity) (Object) this, cir.getReturnValueZ());
        }
    }
}
