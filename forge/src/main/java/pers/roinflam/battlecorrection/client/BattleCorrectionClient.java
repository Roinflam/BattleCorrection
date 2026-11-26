package pers.roinflam.battlecorrection.client;

import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.client.editor.ItemEditorClient;
import pers.roinflam.battlecorrection.event.Subscribers;

/**
 * 客户端那一半的初始化，平台入口在 {@link pers.roinflam.battlecorrection.BattleCorrection#init()} 之后、只在客户端调。
 */
public final class BattleCorrectionClient {

    private BattleCorrectionClient() {
    }

    public static void init() {
        BattleBus.registerAll(Subscribers.CLIENT);
        ItemEditorClient.registerKeys();
    }
}
