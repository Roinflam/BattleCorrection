package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.trace.DamageTracer;

@Mixin(value = CriticalHitEvent.class, remap = false)
public abstract class CriticalHitEventTraceMixin extends PlayerEvent {

    protected CriticalHitEventTraceMixin(Player player) {
        super(player);
    }

    @Shadow
    public abstract float getDamageModifier();

    @Inject(method = "setDamageModifier", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceSetModifier(float mod, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.onCritModifier((CriticalHitEvent) (Object) this, getDamageModifier(), mod);
        }
    }

    @Override
    public void setResult(Result value) {
        if (DamageTracer.active) {
            DamageTracer.onCritResult((CriticalHitEvent) (Object) this, value);
        }
        super.setResult(value);
    }
}
