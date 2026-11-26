package pers.roinflam.battlecorrection.event.impl;

import net.minecraft.world.entity.player.Player;
import pers.roinflam.battlecorrection.event.PlayerTickEvent;

public final class PlayerTickPostEventImpl extends PlayerTickEvent.Post {

    private final Player entity;

    public PlayerTickPostEventImpl(Player entity) {
        this.entity = entity;
    }

    @Override
    public Player getEntity() {
        return entity;
    }
}
