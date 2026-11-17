package pers.roinflam.battlecorrection.mixin.trace;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.trace.DamageTracer;

/**
 * 插件调 EntityDamageEvent.setDamage 时记下是哪个插件（按调用栈上类的 PluginClassLoader 认）
 */
@Pseudo
@Mixin(targets = "org.bukkit.event.entity.EntityDamageEvent", remap = false)
public abstract class EntityDamageEventTraceMixin {

    @Inject(method = {"setDamage(D)V", "setDamage(Lorg/bukkit/event/entity/EntityDamageEvent$DamageModifier;D)V"},
            at = @At("HEAD"), require = 0)
    private void battlecorrection$traceSetDamage(CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.onBukkitSetDamage();
        }
    }
}
