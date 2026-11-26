package pers.roinflam.battlecorrection.fabric;

import net.fabricmc.api.ClientModInitializer;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.client.BattleCorrectionClient;
import pers.roinflam.battlecorrection.fabric.client.FabricClientNetwork;

/**
 * Fabric 客户端入口。Loader 跑完所有模组的主入口才跑这里，网络包类型、配置、注册内容、两端的订阅类都已登记好。
 * 配置界面的入口在 {@link ModMenuIntegration}（Mod Menu 提供模组列表）。
 */
public final class BattleCorrectionFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        FabricClientEvents.init();
        FabricClientNetwork.register();
        BattleCorrectionClient.init();
        // 主入口在客户端上没查，要等客户端事件也声明完，否则客户端订阅类的监听会被误报没人发
        BattleBus.verifyProvided();
    }
}
