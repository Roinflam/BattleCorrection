package pers.roinflam.battlecorrection.fabric.mixin.event;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.LivingHealEvent;
import pers.roinflam.battlecorrection.event.LivingTickEvent;
import pers.roinflam.battlecorrection.event.impl.LivingHealEventImpl;
import pers.roinflam.battlecorrection.event.impl.LivingJumpEventImpl;
import pers.roinflam.battlecorrection.event.impl.LivingUseItemTickEventImpl;

/**
 * {@code LivingEntity} 上的逻辑事件：生物 tick、使用物品 tick、跳跃、回血。位置照 NeoForge 1.21.1 打补丁的同一处。
 * 自己重写跳跃、不调 super 的史莱姆、岩浆怪、马类、骆驼各有一个 mixin（{@code Fabric*JumpMixin}）。
 */
@Mixin(LivingEntity.class)
public abstract class FabricLivingEntityEventsMixin {

    @Shadow
    protected int useItemRemaining;

    /** {@code tick} 第一行，取消则整个 tick 跳过，同 neoforge 模块的 {@code MixinLivingEntityTick}。 */
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void battlecorrection$livingTick(CallbackInfo ci) {
        if (BattleBus.post(new LivingTickEvent((LivingEntity) (Object) this)).isCanceled()) {
            ci.cancel();
        }
    }

    /**
     * {@code updateUsingItem} 第一行：NeoForge 在这里发事件并把结果写回 {@code useItemRemaining}，原版随后才递减，
     * 所以监听把剩余时间加 1 正好抵掉本 tick 的递减。物品为空时 NeoForge 不发。
     * 本模组的事件不可取消（NeoForge 取消时写 -1，本模组的监听不取消）。
     */
    @Inject(method = "updateUsingItem", at = @At("HEAD"))
    private void battlecorrection$useItemTick(ItemStack stack, CallbackInfo ci) {
        if (stack.isEmpty()) {
            return;
        }
        this.useItemRemaining = BattleBus.post(
                new LivingUseItemTickEventImpl((LivingEntity) (Object) this, stack, this.useItemRemaining)).getDuration();
    }

    /**
     * {@code jumpFromGround} 末尾。跳跃力太小时原版在偏移 13 提前返回，TAIL 只挂在最后那个 return 上，
     * 和 NeoForge 把钩子放在 {@code if} 里面的效果一样：没真跳就不发。
     */
    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void battlecorrection$livingJump(CallbackInfo ci) {
        BattleBus.post(new LivingJumpEventImpl((LivingEntity) (Object) this));
    }

    /** {@code heal} 第一行：取消按 0 算，结果 ≤ 0 直接返回（原版没有这个判断，照 NeoForge 补上）。 */
    @Inject(method = "heal", at = @At("HEAD"), cancellable = true)
    private void battlecorrection$livingHeal(float ignored, CallbackInfo ci,
                                             @Local(argsOnly = true) LocalFloatRef amount) {
        LivingHealEvent event = BattleBus.post(new LivingHealEventImpl((LivingEntity) (Object) this, amount.get()));
        float result = event.isCanceled() ? 0.0F : event.getAmount();
        amount.set(result);
        if (result <= 0.0F) {
            ci.cancel();
        }
    }
}
