package pers.roinflam.battlecorrection.event;

import net.minecraft.world.entity.Entity;

/** 玩家近战跳劈暴击时结算倍率。本模组只改倍率，不改「是否暴击」。 */
public abstract class CriticalHitEvent extends PlayerEvent {

    public abstract Entity getTarget();

    /** 原版规则下这一击是不是暴击。 */
    public abstract boolean isVanillaCritical();

    public abstract float getDamageMultiplier();

    public abstract void setDamageMultiplier(float multiplier);
}
