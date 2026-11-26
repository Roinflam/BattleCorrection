package pers.roinflam.battlecorrection.event;

import net.minecraft.world.entity.LivingEntity;
import pers.roinflam.battlecorrection.bus.ICancellableEvent;

/**
 * 生物 tick：{@code LivingEntity.tick()} 开头，可取消（取消后本次 tick 整个跳过），双端都发。
 */
public class LivingTickEvent extends LivingEvent implements ICancellableEvent {
    private final LivingEntity entity;

    public LivingTickEvent(LivingEntity entity) {
        this.entity = entity;
    }

    @Override
    public LivingEntity getEntity() {
        return entity;
    }
}
