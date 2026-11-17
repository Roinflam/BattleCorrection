package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.trace.DamageTracer;

@Mixin(value = ShieldBlockEvent.class, remap = false)
public abstract class ShieldBlockEventTraceMixin extends LivingEvent {

    protected ShieldBlockEventTraceMixin(LivingEntity entity) {
        super(entity);
    }

    @Shadow
    public abstract float getBlockedDamage();

    @Inject(method = "setBlockedDamage", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceSetBlocked(float blocked, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.onSetBlocked((ShieldBlockEvent) (Object) this, getBlockedDamage(), blocked);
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
