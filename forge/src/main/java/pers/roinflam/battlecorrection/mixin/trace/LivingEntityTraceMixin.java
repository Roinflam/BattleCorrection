package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;

/**
 * 伤害追踪在原版受伤管线上的探针。priority 调低，让 HEAD 处的探针排在别的模组前面，读到的是没被改过的入参。
 */
@Mixin(value = LivingEntity.class, priority = 100)
public abstract class LivingEntityTraceMixin {

    @Inject(method = "hurt", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceHurtHead(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.hurtHead((LivingEntity) (Object) this, source, amount, 0);
        }
    }

    @Inject(method = "hurt", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceHurtReturn(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.hurtReturn((LivingEntity) (Object) this, cir.getReturnValueZ(), 0);
        }
    }

    @Inject(method = "actuallyHurt", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceActuallyHurtHead(DamageSource source, float amount, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.actuallyHurtHead((LivingEntity) (Object) this, source, amount);
        }
    }

    @Inject(method = "actuallyHurt", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceActuallyHurtReturn(DamageSource source, float amount, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.actuallyHurtReturn((LivingEntity) (Object) this);
        }
    }

    @Inject(method = "setHealth", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceSetHealth(float health, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.setHealthHead((LivingEntity) (Object) this, health);
        }
    }

    @Inject(method = "getDamageAfterArmorAbsorb", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceArmorHead(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.armorHead((LivingEntity) (Object) this, amount);
        }
    }

    @Inject(method = "getDamageAfterArmorAbsorb", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceArmorReturn(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.armorReturn((LivingEntity) (Object) this, cir.getReturnValueF());
        }
    }

    @Inject(method = "getDamageAfterMagicAbsorb", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceMagicHead(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.magicHead((LivingEntity) (Object) this, amount);
        }
    }

    @Inject(method = "getDamageAfterMagicAbsorb", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceMagicReturn(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.magicReturn((LivingEntity) (Object) this, cir.getReturnValueF());
        }
    }

    @Inject(method = "checkTotemDeathProtection", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceTotemHead(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.totemHead((LivingEntity) (Object) this);
        }
    }

    @Inject(method = "die", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceDie(DamageSource source, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.dieHead((LivingEntity) (Object) this);
        }
    }
}
