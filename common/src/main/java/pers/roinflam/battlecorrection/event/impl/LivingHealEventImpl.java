package pers.roinflam.battlecorrection.event.impl;

import net.minecraft.world.entity.LivingEntity;
import pers.roinflam.battlecorrection.event.LivingHealEvent;

public final class LivingHealEventImpl extends LivingHealEvent {

    private final LivingEntity entity;
    private float amount;

    public LivingHealEventImpl(LivingEntity entity, float amount) {
        this.entity = entity;
        this.amount = amount;
    }

    @Override
    public LivingEntity getEntity() {
        return entity;
    }

    @Override
    public float getAmount() {
        return amount;
    }

    @Override
    public void setAmount(float amount) {
        this.amount = amount;
    }
}
