package pers.roinflam.battlecorrection.client.event.impl;

import net.minecraft.client.gui.screens.Screen;
import pers.roinflam.battlecorrection.client.event.ContainerKeyPressedEvent;

public final class ContainerKeyPressedEventImpl extends ContainerKeyPressedEvent {

    private final Screen screen;
    private final int keyCode;
    private final int scanCode;
    private final int modifiers;

    public ContainerKeyPressedEventImpl(Screen screen, int keyCode, int scanCode, int modifiers) {
        this.screen = screen;
        this.keyCode = keyCode;
        this.scanCode = scanCode;
        this.modifiers = modifiers;
    }

    @Override
    public Screen getScreen() {
        return screen;
    }

    @Override
    public int getKeyCode() {
        return keyCode;
    }

    @Override
    public int getScanCode() {
        return scanCode;
    }

    @Override
    public int getModifiers() {
        return modifiers;
    }
}
