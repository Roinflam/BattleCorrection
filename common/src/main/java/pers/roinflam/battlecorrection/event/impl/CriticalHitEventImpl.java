package pers.roinflam.battlecorrection.event.impl;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import pers.roinflam.battlecorrection.event.CriticalHitEvent;

public final class CriticalHitEventImpl extends CriticalHitEvent {

    private final Player entity;
    private final Entity target;
    private float damageMultiplier;
    private final boolean vanillaCritical;

    public CriticalHitEventImpl(Player entity, Entity target, float damageMultiplier, boolean vanillaCritical) {
        this.entity = entity;
        this.target = target;
        this.damageMultiplier = damageMultiplier;
        this.vanillaCritical = vanillaCritical;
    }

    @Override
    public Player getEntity() {
        return entity;
    }

    @Override
    public Entity getTarget() {
        return target;
    }

    @Override
    public boolean isVanillaCritical() {
        return vanillaCritical;
    }

    @Override
    public float getDamageMultiplier() {
        return damageMultiplier;
    }

    @Override
    public void setDamageMultiplier(float damageMultiplier) {
        this.damageMultiplier = damageMultiplier;
    }
}
