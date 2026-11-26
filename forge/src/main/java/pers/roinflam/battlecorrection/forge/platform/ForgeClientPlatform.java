package pers.roinflam.battlecorrection.forge.platform;

import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import pers.roinflam.battlecorrection.client.platform.ClientPlatform;

import java.util.ArrayList;
import java.util.List;

/** 按键先攒着，等 Forge 发按键注册事件时一起交出去。客户端入口构造期要先 {@link #attach}。 */
public final class ForgeClientPlatform implements ClientPlatform {

    private static final List<KeyMapping> PENDING = new ArrayList<>();
    private static boolean attached;
    private static boolean flushed;

    public static synchronized void attach(IEventBus modEventBus) {
        if (attached) {
            return;
        }
        attached = true;
        modEventBus.addListener(ForgeClientPlatform::onRegisterKeyMappings);
    }

    private static synchronized void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        flushed = true;
        for (KeyMapping key : PENDING) {
            event.register(key);
        }
        PENDING.clear();
    }

    @Override
    public void registerKeyMapping(KeyMapping mapping) {
        synchronized (ForgeClientPlatform.class) {
            if (!attached || flushed) {
                throw new IllegalStateException("按键要在客户端入口构造期、按键注册事件之前登记：" + mapping.getName());
            }
            PENDING.add(mapping);
        }
    }
}
