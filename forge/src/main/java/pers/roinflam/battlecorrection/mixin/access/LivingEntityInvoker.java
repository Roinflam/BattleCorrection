package pers.roinflam.battlecorrection.mixin.access;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

// 不按名字反射：Forge 正式环境是 SRG 名、Fabric 是 intermediary 名，交给 mixin 的映射表去对
@Mixin(LivingEntity.class)
public interface LivingEntityInvoker {

    @Invoker("updatingUsingItem")
    void battlecorrection$updatingUsingItem();
}
