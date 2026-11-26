package pers.roinflam.battlecorrection.event;

import net.minecraft.world.entity.Entity;

/** 玩家挥砍攻击实体（{@code Player#attack} 第一行，蓄力还没清零）。 */
public abstract class AttackEntityEvent extends PlayerEvent {

    public abstract Entity getTarget();
}
