package pers.roinflam.battlecorrection.mixin.trace;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityTraceAccessor {

    @Accessor("lastHurt")
    float battlecorrection$getLastHurt();

    @Accessor("dead")
    boolean battlecorrection$isDead();
}
