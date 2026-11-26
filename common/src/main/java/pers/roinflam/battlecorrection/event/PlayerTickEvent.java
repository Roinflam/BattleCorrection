package pers.roinflam.battlecorrection.event;

/** 玩家 tick。 */
public abstract class PlayerTickEvent extends PlayerEvent {

    /** {@code Player#tick} 末尾，双端都发。 */
    public abstract static class Post extends PlayerTickEvent {
    }
}
