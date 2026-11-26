package pers.roinflam.battlecorrection.forge.forward.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import pers.roinflam.battlecorrection.bus.WeakEventRef;
import pers.roinflam.battlecorrection.client.event.ClientTickEvent;
import pers.roinflam.battlecorrection.client.event.ContainerKeyPressedEvent;

import static pers.roinflam.battlecorrection.forge.forward.ForgeForwarding.forward;
import static pers.roinflam.battlecorrection.forge.forward.ForgeForwarding.forwardTick;
import static pers.roinflam.battlecorrection.forge.forward.ForgeForwarding.target;

/** 客户端事件的直通包装和转发登记，只在客户端装。 */
public final class ForgeClientForwards {

    private ForgeClientForwards() {
    }

    public static void install() {
        forwardTick(TickEvent.ClientTickEvent.class, null,
                target(ClientTickEvent.Post.class, ClientTickPost.class, ClientTickPost::new));
        forward(ScreenEvent.KeyPressed.Post.class, ContainerKeyPressedEvent.class, KeyPressed.class, KeyPressed::new);
    }

    static final class ClientTickPost extends ClientTickEvent.Post {
        ClientTickPost(TickEvent.ClientTickEvent e) {
        }
    }

    static final class KeyPressed extends ContainerKeyPressedEvent {
        private final WeakEventRef<ScreenEvent.KeyPressed.Post> e;

        KeyPressed(ScreenEvent.KeyPressed.Post e) {
            this.e = new WeakEventRef<>(e);
        }

        @Override
        public Screen getScreen() {
            return e.get().getScreen();
        }

        @Override
        public int getKeyCode() {
            return e.get().getKeyCode();
        }

        @Override
        public int getScanCode() {
            return e.get().getScanCode();
        }

        @Override
        public int getModifiers() {
            return e.get().getModifiers();
        }

        @Override
        public boolean isCanceled() {
            return e.get().isCanceled();
        }

        @Override
        public void setCanceled(boolean canceled) {
            e.get().setCanceled(canceled);
        }
    }
}
