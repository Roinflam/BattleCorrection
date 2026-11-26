package pers.roinflam.battlecorrection.utils;

import net.minecraft.world.entity.LivingEntity;
import pers.roinflam.battlecorrection.mixin.access.LivingEntityInvoker;

import javax.annotation.Nonnull;

/**
 * 调 LivingEntity 的私有方法 updatingUsingItem（弓速、使用速度的加速效果用）。
 * <p>
 * 走 {@link LivingEntityInvoker}，不按名字反射：运行期的方法名 Forge 是 SRG、Fabric 是 intermediary，各不相同。
 */
public class ReflectionCache {

    /**
     * 调用 updatingUsingItem 方法（让实体额外推进一次物品使用进度）
     *
     * @param livingEntity 生物实体
     * @return true = 调用成功；调用出错时返回 false（出错会记录日志）
     */
    public static boolean invokeUpdatingUsingItem(@Nonnull LivingEntity livingEntity) {
        try {
            ((LivingEntityInvoker) livingEntity).battlecorrection$updatingUsingItem();
            return true;
        } catch (RuntimeException e) {
            LogUtil.error("调用 updatingUsingItem 失败，本次跳过: " + livingEntity.getName().getString(), e);
        }
        return false;
    }
}
