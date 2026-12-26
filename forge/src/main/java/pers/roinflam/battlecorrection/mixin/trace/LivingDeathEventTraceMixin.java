package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import org.spongepowered.asm.mixin.Mixin;
import pers.roinflam.battlecorrection.trace.DamageTracer;

@Mixin(value = LivingDeathEvent.class, remap = false)
public abstract class LivingDeathEventTraceMixin extends LivingEvent {

    protected LivingDeathEventTraceMixin(LivingEntity entity) {
        super(entity);
    }

    @Override
    public void setCanceled(boolean cancel) {
        if (DamageTracer.active) {
            DamageTracer.onDeathCanceled(getEntity(), cancel);
        }
        super.setCanceled(cancel);
    }
}
