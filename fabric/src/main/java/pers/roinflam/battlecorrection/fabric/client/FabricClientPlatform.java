package pers.roinflam.battlecorrection.fabric.client;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import pers.roinflam.battlecorrection.client.platform.ClientPlatform;

/** Fabric 没有按键注册事件可等，当场交给 Fabric API；要在客户端入口里调。 */
public final class FabricClientPlatform implements ClientPlatform {

    @Override
    public void registerKeyMapping(KeyMapping mapping) {
        KeyBindingHelper.registerKeyBinding(mapping);
    }
}
