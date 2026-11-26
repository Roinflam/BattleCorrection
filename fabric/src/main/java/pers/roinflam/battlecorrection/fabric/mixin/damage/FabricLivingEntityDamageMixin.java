package pers.roinflam.battlecorrection.fabric.mixin.damage;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.damage.LivingAttackEvent;
import pers.roinflam.battlecorrection.event.damage.LivingDamageEvent;
import pers.roinflam.battlecorrection.event.damage.LivingHurtEvent;

/**
 * 非玩家生物的伤害三段，位置同 NeoForge 侧的 {@code DamageStages}。玩家走 {@link FabricPlayerDamageMixin}
 * （{@code Player.actuallyHurt} 不调 super）。
 * <p>
 * 原版 {@code actuallyHurt} 的 float 局部：槽 2 = 参数 amount（反复重赋值），槽 3 = 护甲和魔法减免后的值，
 * 槽 4 = 被吸收掉的量。按类型数序号时参数也算：槽 2 = 0、槽 3 = 1、槽 4 = 2。
 * 原版没有 NeoForge 的伤害容器栈，嵌套 {@code hurt} 天然互不影响，不用像 NeoForge 侧那样弹漏下的容器。
 * </p>
 */
@Mixin(LivingEntity.class)
public abstract class FabricLivingEntityDamageMixin {

    /** 攻击阶段：{@code hurt} 第一行。玩家由 {@code Player.hurt} 那份发，这里跳过免得发两次。 */
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void battlecorrection$attackStage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof Player) {
            return;
        }
        if (BattleBus.post(new LivingAttackEvent(self, source, amount)).isCanceled()) {
            cir.setReturnValue(false);
        }
    }

    /**
     * 受伤阶段：{@code actuallyHurt} 第一行。{@code isInvulnerableTo} 为真时不发（原版下一行会自己返回）。
     * 取消或结果 ≤ 0 直接返回，这时只有无敌时间已经写下。
     * 不能挂在 {@code getDamageAfterArmorAbsorb} 调用前：那时参数已经压栈，改槽 2 对这次调用不生效。
     */
    @Inject(method = "actuallyHurt", at = @At("HEAD"), cancellable = true)
    private void battlecorrection$hurtStage(DamageSource source, float ignored, CallbackInfo ci,
                                            @Local(argsOnly = true) LocalFloatRef amount) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.isInvulnerableTo(source)) {
            return;
        }
        LivingHurtEvent event = BattleBus.post(new LivingHurtEvent(self, source, amount.get()));
        if (event.isCanceled() || event.getAmount() <= 0.0F) {
            ci.cancel();
            return;
        }
        amount.set(event.getAmount());
    }

    /**
     * 伤害阶段：借槽 4（被吸收量）存完的位置发，原样返回槽 4，改的是参数槽 2。
     * 这时第一次 {@code setAbsorptionAmount} 已扣过吸收、吸收统计已按「槽 3 − 槽 2」定了，后面只剩扣血。
     * 全被吸收时照样发（值为 0）；取消按 0 算，原版 {@code if (amount != 0)} 自然跳过扣血。
     */
    @ModifyVariable(method = "actuallyHurt", at = @At("STORE"), ordinal = 2)
    private float battlecorrection$damageStage(float absorbed,
                                               @Local(argsOnly = true) DamageSource source,
                                               @Local(argsOnly = true) LocalFloatRef amount) {
        LivingEntity self = (LivingEntity) (Object) this;
        LivingDamageEvent event = BattleBus.post(new LivingDamageEvent(self, source, amount.get()));
        amount.set(event.isCanceled() ? 0.0F : event.getAmount());
        return absorbed;
    }

    /**
     * 跳过扣血之后的第二次 {@code setAbsorptionAmount(吸收 − amount)}，对齐 NeoForge 1.21.1（它删了这一句）。
     * 原版不改值时这一句是空操作（吸收已扣到 0）；伤害阶段把值改大或给了吸收时，不跳过就会再从吸收里扣一遍。
     * {@code Player.actuallyHurt} 只有一次，玩家不受影响。
     */
    @WrapWithCondition(method = "actuallyHurt",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;setAbsorptionAmount(F)V",
                    ordinal = 1))
    private boolean battlecorrection$skipSecondAbsorption(LivingEntity self, float value) {
        return false;
    }
}
