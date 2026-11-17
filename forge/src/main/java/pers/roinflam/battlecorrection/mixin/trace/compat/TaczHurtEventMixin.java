package pers.roinflam.battlecorrection.mixin.trace.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.compat.TaczTrace;

/**
 * 枪械命中事件：构造时的值是子弹算出来的，派发完的值在 hurt 时从同一个事件对象上读；中间谁改了由 setter 报
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.api.event.common.EntityHurtByGunEvent$Pre", remap = false)
public abstract class TaczHurtEventMixin {

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void battlecorrection$created(CallbackInfo ci) {
        if (DamageTracer.active) {
            TaczTrace.preCreated(this);
        }
    }

    @Inject(method = "setBaseAmount", at = @At("HEAD"), require = 0)
    private void battlecorrection$base(float value, CallbackInfo ci) {
        if (DamageTracer.active) {
            TaczTrace.preSet(this, "base", value);
        }
    }

    @Inject(method = "setHeadshotMultiplier", at = @At("HEAD"), require = 0)
    private void battlecorrection$mult(float value, CallbackInfo ci) {
        if (DamageTracer.active) {
            TaczTrace.preSet(this, "mult", value);
        }
    }

    @Inject(method = "setHeadshot", at = @At("HEAD"), require = 0)
    private void battlecorrection$head(boolean value, CallbackInfo ci) {
        if (DamageTracer.active) {
            TaczTrace.preSet(this, "head", value ? 1F : 0F);
        }
    }
}
