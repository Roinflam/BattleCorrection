package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;

/**
 * 玩家覆写了 hurt（难度缩放）和 actuallyHurt（不调 super），要单独挂；attack 里拆攻击方的数值
 */
@Mixin(value = Player.class, priority = 100)
public abstract class PlayerTraceMixin {

    @Inject(method = "hurt", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceHurtHead(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.hurtHead((Player) (Object) this, source, amount, 1);
        }
    }

    @Inject(method = "hurt", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceHurtReturn(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.hurtReturn((Player) (Object) this, cir.getReturnValueZ(), 1);
        }
    }

    @Inject(method = "actuallyHurt", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceActuallyHurtHead(DamageSource source, float amount, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.actuallyHurtHead((Player) (Object) this, source, amount);
        }
    }

    @Inject(method = "actuallyHurt", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceActuallyHurtReturn(DamageSource source, float amount, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.actuallyHurtReturn((Player) (Object) this);
        }
    }

    @Inject(method = "attack", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceAttackStart(Entity target, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.attackStart(target);
        }
    }

    @ModifyArg(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            index = 1, require = 0)
    private float battlecorrection$traceAttackDamage(float amount) {
        if (DamageTracer.active) {
            DamageTracer.playerAttack((Player) (Object) this, amount);
        }
        return amount;
    }

    @ModifyArg(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            index = 1, require = 0)
    private float battlecorrection$traceSweepDamage(float amount) {
        if (DamageTracer.active) {
            DamageTracer.playerSweep((Player) (Object) this, amount);
        }
        return amount;
    }
}
