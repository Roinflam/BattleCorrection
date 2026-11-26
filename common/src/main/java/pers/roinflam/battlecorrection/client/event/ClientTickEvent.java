package pers.roinflam.battlecorrection.client.event;

import pers.roinflam.battlecorrection.bus.Event;

/** 客户端 tick。 */
public abstract class ClientTickEvent extends Event {

    /** 客户端 tick 末尾。 */
    public abstract static class Post extends ClientTickEvent {
    }
}
