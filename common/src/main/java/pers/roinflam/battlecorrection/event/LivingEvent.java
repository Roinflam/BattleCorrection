package pers.roinflam.battlecorrection.event;

import net.minecraft.world.entity.LivingEntity;

/** 和某个生物有关的事件。 */
public abstract class LivingEvent extends EntityEvent {

    @Override
    public abstract LivingEntity getEntity();

    /** 生物起跳之后（{@code jumpFromGround} 末尾，以及自己重写跳跃的几种生物的对应位置）。 */
    public abstract static class LivingJumpEvent extends LivingEvent {
    }
}
