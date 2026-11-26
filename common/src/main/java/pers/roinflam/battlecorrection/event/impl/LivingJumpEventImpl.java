package pers.roinflam.battlecorrection.event.impl;

import net.minecraft.world.entity.LivingEntity;
import pers.roinflam.battlecorrection.event.LivingEvent;

public final class LivingJumpEventImpl extends LivingEvent.LivingJumpEvent {

    private final LivingEntity entity;

    public LivingJumpEventImpl(LivingEntity entity) {
        this.entity = entity;
    }

    @Override
    public LivingEntity getEntity() {
        return entity;
    }
}
