package pers.roinflam.battlecorrection.event.impl;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import pers.roinflam.battlecorrection.event.AttackEntityEvent;

public final class AttackEntityEventImpl extends AttackEntityEvent {

    private final Player entity;
    private final Entity target;

    public AttackEntityEventImpl(Player entity, Entity target) {
        this.entity = entity;
        this.target = target;
    }

    @Override
    public Player getEntity() {
        return entity;
    }

    @Override
    public Entity getTarget() {
        return target;
    }
}
