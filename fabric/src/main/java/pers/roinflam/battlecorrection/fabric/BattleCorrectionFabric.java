package pers.roinflam.battlecorrection.fabric;

import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry;
import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeModConfigEvents;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.neoforged.fml.config.ModConfig;
import pers.roinflam.battlecorrection.BattleCorrection;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.command.ModCommands;
import pers.roinflam.battlecorrection.config.ConfigAttribute;
import pers.roinflam.battlecorrection.config.ConfigBattle;
import pers.roinflam.battlecorrection.fabric.network.FabricNetwork;
import pers.roinflam.battlecorrection.platform.Services;
import pers.roinflam.battlecorrection.utils.Reference;
import pers.roinflam.battlecorrection.utils.util.MagicDamageClassifier;

import java.lang.reflect.InvocationTargetException;

import static pers.roinflam.battlecorrection.BattleCorrection.LOGGER;

/**
 * Fabric 主入口，客户端和专用服都会调。先后照 NeoForge 入口：事件来源 → 网络 → 配置 → 通用初始化（订阅类、注册内容）
 * → 饰品栏后端 → 命令。和 NeoForge 的差别：
 * <ul>
 *   <li>配置在通用初始化之前登记：Forge Config API Port 登记时当场读文件，注册内容的构造期就能读到配置；</li>
 *   <li>属性不在这里注册，建默认属性表时已经注册好了（{@link FabricAttributes}）；</li>
 *   <li>没有通用设置阶段，饰品栏后端直接在入口末尾装（入口在主线程上逐个模组执行）；</li>
 *   <li>专用服在这里查转发表；客户端要等客户端入口把客户端事件也声明完再查。</li>
 * </ul>
 */
public final class BattleCorrectionFabric implements ModInitializer {

    /** F3 的 Trinkets 后端入口，按类名装载：没装 Trinkets 时这个类和它引用的 Trinkets 类都不会被加载。 */
    private static final String TRINKETS_INTEGRATION = "pers.roinflam.battlecorrection.fabric.compat.trinkets.TrinketsIntegration";

    @Override
    public void onInitialize() {
        FabricLogicEvents.init();
        FabricNetwork.register();
        registerConfig();

        BattleCorrection.init();

        installSlotBackend();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, selection) -> ModCommands.register(dispatcher));

        if (!Services.platform().isClient()) {
            BattleBus.verifyProvided();
        }
        LOGGER.info("战斗修正模组 - 注册完成");
    }

    /**
     * 先挂回调再登记：Forge Config API Port 在登记时当场读文件，回调挂晚了第一次加载就收不到。
     * 重载回调可能在文件监视线程上执行，两个回调本身都按这个前提写。
     */
    private static void registerConfig() {
        NeoForgeModConfigEvents.loading(Reference.MOD_ID).register(config -> {
            if (config.getSpec() == ConfigAttribute.SPEC) {
                ConfigAttribute.onLoaded();
            }
            MagicDamageClassifier.invalidateCache();
        });
        NeoForgeModConfigEvents.reloading(Reference.MOD_ID).register(config -> MagicDamageClassifier.invalidateCache());
        NeoForgeModConfigEvents.unloading(Reference.MOD_ID).register(config -> MagicDamageClassifier.invalidateCache());

        NeoForgeConfigRegistry.INSTANCE.register(Reference.MOD_ID, ModConfig.Type.COMMON, ConfigBattle.SPEC,
                "battlecorrection-battle.toml");
        NeoForgeConfigRegistry.INSTANCE.register(Reference.MOD_ID, ModConfig.Type.COMMON, ConfigAttribute.SPEC,
                "battlecorrection-attribute.toml");
    }

    private static void installSlotBackend() {
        if (!Services.platform().isModLoaded("trinkets")) {
            LOGGER.info("未检测到 Trinkets，饰品栏功能将被禁用");
            return;
        }
        try {
            Class.forName(TRINKETS_INTEGRATION).getMethod("init").invoke(null);
        } catch (ClassNotFoundException e) {
            LOGGER.warn("检测到 Trinkets，但这个版本未包含 Trinkets 后端，饰品栏功能将被禁用");
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Trinkets 后端初始化失败", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Trinkets 后端入口不可用：" + TRINKETS_INTEGRATION, e);
        }
    }
}
