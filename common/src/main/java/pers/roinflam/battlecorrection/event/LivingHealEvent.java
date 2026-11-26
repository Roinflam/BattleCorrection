package pers.roinflam.battlecorrection.event;

import pers.roinflam.battlecorrection.bus.ICancellableEvent;

/** 生物回血（{@code LivingEntity#heal} 开头），可改回血量、可取消。 */
public abstract class LivingHealEvent extends LivingEvent implements ICancellableEvent {

    public abstract float getAmount();

    public abstract void setAmount(float amount);
}
