package pers.roinflam.battlecorrection.mixin.trace;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;

/**
 * 混合端（Mohist 系）把护甲、抗性、吸收拆成 Bukkit 的伤害修正项，再发一次 EntityDamageEvent 给插件改。
 * 纯 Forge 没有这个类，@Pseudo 让它静默跳过；不引用任何 Bukkit 类，返回值按 Object 取、反射读。
 */
@Pseudo
@Mixin(targets = "org.bukkit.craftbukkit.v1_20_R1.event.CraftEventFactory", remap = false)
public abstract class CraftEventFactoryTraceMixin {

    @Inject(method = "handleLivingEntityDamageEvent", at = @At("HEAD"), require = 0)
    private static void battlecorrection$traceBukkitHead(CallbackInfoReturnable<Object> cir) {
        if (DamageTracer.active) {
            DamageTracer.bukkitHead();
        }
    }

    @Inject(method = "handleLivingEntityDamageEvent", at = @At("RETURN"), require = 0)
    private static void battlecorrection$traceBukkitReturn(CallbackInfoReturnable<Object> cir) {
        if (DamageTracer.active) {
            DamageTracer.bukkitReturn(cir.getReturnValue());
        }
    }
}
