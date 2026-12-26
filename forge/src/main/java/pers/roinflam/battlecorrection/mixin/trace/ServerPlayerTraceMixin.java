package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;

/**
 * ServerPlayer.hurt 在调 super 之前就可能直接返回（PvP 关闭、出生保护），不挂这一层这些伤害连记录都没有
 */
@Mixin(value = ServerPlayer.class, priority = 100)
public abstract class ServerPlayerTraceMixin {

    @Inject(method = "hurt", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceHurtHead(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.hurtHead((ServerPlayer) (Object) this, source, amount, 2);
        }
    }

    @Inject(method = "hurt", at = @At("RETURN"), require = 0)
    private void battlecorrection$traceHurtReturn(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (DamageTracer.active) {
            DamageTracer.hurtReturn((ServerPlayer) (Object) this, cir.getReturnValueZ(), 2);
        }
    }

    // ServerPlayer.die 不调 super，玩家的死亡要在这一层看
    @Inject(method = "die", at = @At("HEAD"), require = 0)
    private void battlecorrection$traceDie(DamageSource source, CallbackInfo ci) {
        if (DamageTracer.active) {
            DamageTracer.dieHead((ServerPlayer) (Object) this);
        }
    }
}
