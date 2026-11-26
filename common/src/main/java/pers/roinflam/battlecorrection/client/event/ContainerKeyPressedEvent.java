package pers.roinflam.battlecorrection.client.event;

import net.minecraft.client.gui.screens.Screen;
import pers.roinflam.battlecorrection.bus.Event;
import pers.roinflam.battlecorrection.bus.ICancellableEvent;

/**
 * 开着界面时按下了一个界面自己没处理的键（NeoForge 的 {@code ScreenEvent.KeyPressed.Post}）。
 * 监听处理了这个键就取消，表示已处理。Fabric 侧只对容器界面发，并且先滤掉容器界面自己会处理的键。
 */
public abstract class ContainerKeyPressedEvent extends Event implements ICancellableEvent {

    public abstract Screen getScreen();

    public abstract int getKeyCode();

    public abstract int getScanCode();

    public abstract int getModifiers();
}
