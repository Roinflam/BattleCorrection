package pers.roinflam.battlecorrection.event;

import net.minecraft.world.entity.player.Player;

/** 和某个玩家有关的事件。 */
public abstract class PlayerEvent extends LivingEvent {

    @Override
    public abstract Player getEntity();

    /** 玩家登录完成（{@code PlayerList#placeNewPlayer} 最后）。 */
    public abstract static class PlayerLoggedInEvent extends PlayerEvent {
    }

    /** 玩家下线（{@code PlayerList#remove} 第一行，存盘之前）。 */
    public abstract static class PlayerLoggedOutEvent extends PlayerEvent {
    }

    /** 玩家重生完成。 */
    public abstract static class PlayerRespawnEvent extends PlayerEvent {
        /** 是不是从末地回来（而不是死亡重生）。 */
        public abstract boolean isEndConquered();
    }
}
