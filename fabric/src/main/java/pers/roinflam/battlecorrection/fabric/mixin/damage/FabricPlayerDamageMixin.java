package pers.roinflam.battlecorrection.fabric.mixin.damage;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.world.damagesource.DamageSource;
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
 * 玩家的伤害三段。{@code Player.actuallyHurt} 不调 super，局部变量槽位同 {@link FabricLivingEntityDamageMixin}，
 * 只有一次 {@code setAbsorptionAmount}。方法里调用指令的所有者写的是 {@code Player}，以后加 INVOKE 注入点要写 {@code Player}。
 * 蓄力重置不用挪：本模组读的是 {@code Player.attack} 开头拍的快照。
 */
@Mixin(Player.class)
public abstract class FabricPlayerDamageMixin {

    /** 攻击阶段：{@code Player.hurt} 第一行（无敌、创造、难度缩放之前），同 NeoForge 侧。 */
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void battlecorrection$attackStage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (BattleBus.post(new LivingAttackEvent((Player) (Object) this, source, amount)).isCanceled()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "actuallyHurt", at = @At("HEAD"), cancellable = true)
    private void battlecorrection$hurtStage(DamageSource source, float ignored, CallbackInfo ci,
                                            @Local(argsOnly = true) LocalFloatRef amount) {
        Player self = (Player) (Object) this;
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

    @ModifyVariable(method = "actuallyHurt", at = @At("STORE"), ordinal = 2)
    private float battlecorrection$damageStage(float absorbed,
                                               @Local(argsOnly = true) DamageSource source,
                                               @Local(argsOnly = true) LocalFloatRef amount) {
        Player self = (Player) (Object) this;
        LivingDamageEvent event = BattleBus.post(new LivingDamageEvent(self, source, amount.get()));
        amount.set(event.isCanceled() ? 0.0F : event.getAmount());
        return absorbed;
    }
}
