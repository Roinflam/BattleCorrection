package pers.roinflam.battlecorrection.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import pers.roinflam.battlecorrection.config.ClothConfigScreen;

/** Mod Menu 模组列表里的「配置」按钮。Mod Menu 是可选的，没装时这个类不会被加载。 */
public final class ModMenuIntegration implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return ClothConfigScreen::createConfigScreen;
    }
}
