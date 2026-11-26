package pers.roinflam.battlecorrection.fabric.mixin.event;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.impl.AttackEntityEventImpl;
import pers.roinflam.battlecorrection.event.impl.CriticalHitEventImpl;
import pers.roinflam.battlecorrection.event.impl.PlayerTickPostEventImpl;

/** {@code Player} 上的逻辑事件：挥砍攻击、跳劈暴击倍率、玩家 tick 末尾。 */
@Mixin(Player.class)
public abstract class FabricPlayerEventsMixin {

    /**
     * {@code attack} 第一行，同 NeoForge 的 {@code onPlayerAttackTarget}。蓄力要到 {@code hurt} 之前才清零，
     * 监听在这里拍的蓄力快照就是出手时的值。
     */
    @Inject(method = "attack", at = @At("HEAD"))
    private void battlecorrection$attackEntity(Entity target, CallbackInfo ci) {
        BattleBus.post(new AttackEntityEventImpl((Player) (Object) this, target));
    }

    /**
     * {@code attack} 里唯一的 1.5F（偏移 343，只在原版判成暴击的分支里读），换成事件给的倍率。
     * NeoForge 每次攻击都发、非暴击时倍率不生效；本模组的监听只改倍率，所以只在暴击时发，结果一样。
     */
    @ModifyExpressionValue(method = "attack", at = @At(value = "CONSTANT", args = "floatValue=1.5F"))
    private float battlecorrection$criticalHit(float vanilla, @Local(argsOnly = true) Entity target) {
        return BattleBus.post(new CriticalHitEventImpl((Player) (Object) this, target, vanilla, true))
                .getDamageMultiplier();
    }

    /** {@code Player.tick} 末尾（方法里只有一个 return），同 NeoForge 的 {@code firePlayerTickPost}。 */
    @Inject(method = "tick", at = @At("TAIL"))
    private void battlecorrection$playerTickPost(CallbackInfo ci) {
        BattleBus.post(new PlayerTickPostEventImpl((Player) (Object) this));
    }
}
