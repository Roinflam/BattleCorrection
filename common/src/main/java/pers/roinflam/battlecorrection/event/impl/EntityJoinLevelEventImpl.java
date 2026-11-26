package pers.roinflam.battlecorrection.event.impl;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import pers.roinflam.battlecorrection.event.EntityJoinLevelEvent;

public final class EntityJoinLevelEventImpl extends EntityJoinLevelEvent {

    private final Entity entity;
    private final Level level;

    public EntityJoinLevelEventImpl(Entity entity, Level level) {
        this.entity = entity;
        this.level = level;
    }

    @Override
    public Entity getEntity() {
        return entity;
    }

    @Override
    public Level getLevel() {
        return level;
    }
}
