package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;

/**
 * Forge 发伤害事件的几个入口：事件前后的数值是检查点，返回值告诉我们有没有被取消。
 * 事件总线本身在引导层，mixin 进不去，所以挂在这里和事件类上。
 */
@Mixin(value = ForgeHooks.class, priority = 100, remap = false)
public abstract class ForgeHooksTraceMixin {

    @Inject(method = "onLivingAttack", at = @At("RETURN"), require = 0)
    private static void battlecorrection$traceAttack(LivingEntity entity, DamageSource src, float amount,
                                                     CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.attackResult(entity, cir.getReturnValueZ());
        }
    }

    @Inject(method = "onPlayerAttack", at = @At("RETURN"), require = 0)
    private static void battlecorrection$tracePlayerAttack(LivingEntity entity, DamageSource src, float amount,
                                                           CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.attackResult(entity, cir.getReturnValueZ());
        }
    }

    @Inject(method = "onShieldBlock", at = @At("RETURN"), require = 0)
    private static void battlecorrection$traceShield(LivingEntity blocker, DamageSource source, float blocked,
                                                     CallbackInfoReturnable<ShieldBlockEvent> cir) {
        if (DamageTracer.active) {
            DamageTracer.shieldResult(blocker, cir.getReturnValue());
        }
    }

    @Inject(method = "onLivingHurt", at = @At("HEAD"), require = 0)
    private static void battlecorrection$traceHurtHead(LivingEntity entity, DamageSource src, float amount,
                                                       CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.hurtEventHead(entity, amount);
        }
    }

    @Inject(method = "onLivingHurt", at = @At("RETURN"), require = 0)
    private static void battlecorrection$traceHurtReturn(LivingEntity entity, DamageSource src, float amount,
                                                         CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.hurtEventReturn(entity, cir.getReturnValueF());
        }
    }

    @Inject(method = "onLivingDamage", at = @At("HEAD"), require = 0)
    private static void battlecorrection$traceDamageHead(LivingEntity entity, DamageSource src, float amount,
                                                         CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.damageEventHead(entity, amount);
        }
    }

    @Inject(method = "onLivingDamage", at = @At("RETURN"), require = 0)
    private static void battlecorrection$traceDamageReturn(LivingEntity entity, DamageSource src, float amount,
                                                           CallbackInfoReturnable<Float> cir) {
        if (DamageTracer.active) {
            DamageTracer.damageEventReturn(entity, cir.getReturnValueF());
        }
    }

    @Inject(method = "getCriticalHit", at = @At("HEAD"), require = 0)
    private static void battlecorrection$traceCritHead(Player player, Entity target, boolean vanillaCritical, float damageModifier,
                                                       CallbackInfoReturnable<CriticalHitEvent> cir) {
        if (DamageTracer.active) {
            DamageTracer.critHead(player, target);
        }
    }

    @Inject(method = "getCriticalHit", at = @At("RETURN"), require = 0)
    private static void battlecorrection$traceCritReturn(Player player, Entity target, boolean vanillaCritical, float damageModifier,
                                                         CallbackInfoReturnable<CriticalHitEvent> cir) {
        if (DamageTracer.active) {
            DamageTracer.critReturn(player, target, vanillaCritical, damageModifier, cir.getReturnValue());
        }
    }
}
