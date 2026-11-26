package pers.roinflam.battlecorrection.event;

import net.minecraft.world.item.ItemStack;

/** 生物使用物品（拉弓、吃喝、举盾等）。 */
public abstract class LivingEntityUseItemEvent extends LivingEvent {

    public abstract ItemStack getItem();

    /** 还要用多少 tick。 */
    public abstract int getDuration();

    public abstract void setDuration(int duration);

    /** 每 tick 一次（{@code updateUsingItem} 开头），改的剩余时间写回原版字段，再由原版本 tick 递减。 */
    public abstract static class Tick extends LivingEntityUseItemEvent {
    }
}
