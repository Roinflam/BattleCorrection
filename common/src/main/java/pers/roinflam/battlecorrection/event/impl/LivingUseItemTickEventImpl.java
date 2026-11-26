package pers.roinflam.battlecorrection.event.impl;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.event.LivingEntityUseItemEvent;

public final class LivingUseItemTickEventImpl extends LivingEntityUseItemEvent.Tick {

    private final LivingEntity entity;
    private final ItemStack item;
    private int duration;

    public LivingUseItemTickEventImpl(LivingEntity entity, ItemStack item, int duration) {
        this.entity = entity;
        this.item = item;
        this.duration = duration;
    }

    @Override
    public LivingEntity getEntity() {
        return entity;
    }

    @Override
    public ItemStack getItem() {
        return item;
    }

    @Override
    public int getDuration() {
        return duration;
    }

    @Override
    public void setDuration(int duration) {
        this.duration = duration;
    }
}
