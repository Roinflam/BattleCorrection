package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At;
import pers.roinflam.battlecorrection.trace.DamageTracer;

@Mixin(value = LivingAttackEvent.class, remap = false)
public abstract class LivingAttackEventTraceMixin extends LivingEvent {

    protected LivingAttackEventTraceMixin(LivingEntity entity) {
        super(entity);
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
