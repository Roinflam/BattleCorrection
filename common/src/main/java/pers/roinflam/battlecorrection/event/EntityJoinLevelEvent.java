package pers.roinflam.battlecorrection.event;

import net.minecraft.world.level.Level;

/**
 * 实体加入世界之前。本模组的监听只管服务端、都不取消；
 * NeoForge 侧的包装照样实现取消接口，别的模组取消之后本模组后面的普通监听跳过。
 */
public abstract class EntityJoinLevelEvent extends EntityEvent {

    public abstract Level getLevel();
}
