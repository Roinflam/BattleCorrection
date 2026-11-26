package pers.roinflam.battlecorrection.mixin.access;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

// 反射按名字找在 Fabric 正式环境里找不到（运行期是 intermediary 名），用 invoker 交给 mixin 重映射
@Mixin(LivingEntity.class)
public interface LivingEntityInvoker {

    @Invoker("updatingUsingItem")
    void battlecorrection$updatingUsingItem();
}
