package pers.roinflam.battlecorrection.mixin.trace.compat;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.compat.SlashBladeTrace;

import java.util.List;
import java.util.function.Consumer;

/**
 * 次元斩这类斩击实体：areaAttack 里按统一公式算好再交给 doAttackWith 调 hurt。
 * areaAttack 是泛型方法，擦除后第一个参数是 Entity，描述符照擦除后的写
 */
@Pseudo
@Mixin(targets = "mods.flammpfeil.slashblade.util.AttackManager", remap = false)
public abstract class SlashBladeAttackManagerMixin {

    @Inject(method = "areaAttack(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Consumer;DZZFLjava/util/List;)Ljava/util/List;",
            at = @At("HEAD"), require = 0)
    private static void battlecorrection$areaHead(Entity owner, Consumer<?> beforeHit, double reach, boolean forceHit, boolean resetHit,
                                                  float comboRatio, List<?> exclude, CallbackInfoReturnable<List<Entity>> cir) {
        if (DamageTracer.active) {
            SlashBladeTrace.areaStart(owner, comboRatio);
        }
    }

    @Inject(method = "areaAttack(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Consumer;DZZFLjava/util/List;)Ljava/util/List;",
            at = @At("RETURN"), require = 0)
    private static void battlecorrection$areaReturn(Entity owner, Consumer<?> beforeHit, double reach, boolean forceHit, boolean resetHit,
                                                    float comboRatio, List<?> exclude, CallbackInfoReturnable<List<Entity>> cir) {
        SlashBladeTrace.areaEnd();
    }

    @Inject(method = "doAttackWith", at = @At("HEAD"), require = 0)
    private static void battlecorrection$attackWith(DamageSource src, float amount, Entity target, boolean forceHit, boolean resetHit,
                                                    CallbackInfo ci) {
        if (DamageTracer.active) {
            SlashBladeTrace.attackWith(src, amount, target);
        }
    }
}
