package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.trace.DamageTracer;

/**
 * 谁在 LivingHurtEvent 里改了数值、谁取消了它。
 * setCanceled 定义在引导层的 Event 上改不了，这里给子类补一个覆写，调用者照样调到它。
 */
@Mixin(value = LivingHurtEvent.class, remap = false)
public abstract class LivingHurtEventTraceMixin extends LivingEvent {

    protected LivingHurtEventTraceMixin(LivingEntity entity) {
        super(entity);
    }

    @Shadow
    public abstract float getAmount();

    @Unique
    private float battlecorrection$oldAmount;

    // HEAD 只记旧值，RETURN 才算改成了：有模组（Goetic Legacy）会在 HEAD 取消别人的 setAmount
    @Inject(method = "setAmount", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceSetAmountHead(float amount, CallbackInfo ci) {
        if (DamageTracer.active) {
            battlecorrection$oldAmount = getAmount();
        }
    }

    @Inject(method = "setAmount", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceSetAmount(float amount, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.onSetAmount(this, battlecorrection$oldAmount, getAmount());
        }
    }

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceCreated(CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.eventCreated(this);
        }
    }

    @Override
    public void setCanceled(boolean cancel) {
        if (DamageTracer.active) {
            DamageTracer.onCancel(this, cancel);
        }
        super.setCanceled(cancel);
    }
}
