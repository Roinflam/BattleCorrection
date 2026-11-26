package pers.roinflam.battlecorrection.forge;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import pers.roinflam.battlecorrection.client.BattleCorrectionClient;
import pers.roinflam.battlecorrection.client.trace.TraceConfigEntries;
import pers.roinflam.battlecorrection.config.ClothConfigScreen;
import pers.roinflam.battlecorrection.forge.platform.ForgeClientPlatform;

/** Forge 入口的客户端那一半，只在物理客户端上由 {@link BattleCorrectionForge} 调。 */
public final class BattleCorrectionForgeClient {

    private BattleCorrectionForgeClient() {
    }

    static void init(IEventBus modEventBus) {
        ForgeClientPlatform.attach(modEventBus);
        BattleCorrectionClient.init();

        TraceConfigEntries.install();
        ModLoadingContext.get().registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(
                        (minecraft, screen) -> ClothConfigScreen.createConfigScreen(screen)
                )
        );
    }
}
