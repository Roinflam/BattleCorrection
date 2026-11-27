package pers.roinflam.battlecorrection.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import pers.roinflam.battlecorrection.client.EffectIconFilter;

import java.util.Collection;

@Mixin(Gui.class)
public abstract class GuiEffectsMixin {

    // 用 ModifyVariable 而不是 Redirect，别的模组改同一处调用时不会冲突
    @ModifyVariable(method = "renderEffects", ordinal = 0,
            at = @At(value = "INVOKE_ASSIGN", target = "Lnet/minecraft/client/player/LocalPlayer;getActiveEffects()Ljava/util/Collection;"))
    private Collection<MobEffectInstance> battlecorrection$hideEffects(Collection<MobEffectInstance> effects) {
        return EffectIconFilter.visible(effects);
    }
}
