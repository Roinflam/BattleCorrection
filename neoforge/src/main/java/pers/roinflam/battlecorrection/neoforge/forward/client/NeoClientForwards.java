package pers.roinflam.battlecorrection.neoforge.forward.client;

import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import pers.roinflam.battlecorrection.bus.WeakEventRef;
import pers.roinflam.battlecorrection.client.event.ClientTickEvent;
import pers.roinflam.battlecorrection.client.event.ContainerKeyPressedEvent;

import static pers.roinflam.battlecorrection.neoforge.forward.NeoForwarding.forward;

/** 客户端事件的直通包装和转发登记，只在客户端装。 */
public final class NeoClientForwards {

    private NeoClientForwards() {
    }

    public static void install() {
        forward(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, ClientTickEvent.Post.class, ClientTickPost.class,
                ClientTickPost::new);
        forward(ScreenEvent.KeyPressed.Post.class, ContainerKeyPressedEvent.class, KeyPressed.class, KeyPressed::new);
    }

    static final class ClientTickPost extends ClientTickEvent.Post {
        ClientTickPost(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) {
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
