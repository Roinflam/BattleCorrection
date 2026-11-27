package pers.roinflam.battlecorrection.mixin.client;

import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import pers.roinflam.battlecorrection.client.EffectIconFilter;

import java.util.Collection;

@Mixin(EffectRenderingInventoryScreen.class)
public abstract class EffectScreenMixin {

    @ModifyVariable(method = "renderEffects", ordinal = 0,
            at = @At(value = "INVOKE_ASSIGN", target = "Lnet/minecraft/client/player/LocalPlayer;getActiveEffects()Ljava/util/Collection;"))
    private Collection<MobEffectInstance> battlecorrection$hideEffects(Collection<MobEffectInstance> effects) {
        return EffectIconFilter.visible(effects);
    }
}
