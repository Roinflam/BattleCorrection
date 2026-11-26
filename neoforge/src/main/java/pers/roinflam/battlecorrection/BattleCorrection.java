package pers.roinflam.battlecorrection;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.event.Subscribers;
import pers.roinflam.battlecorrection.init.ModAttributes;
import pers.roinflam.battlecorrection.init.ModCreativeTabs;
import pers.roinflam.battlecorrection.init.ModItems;
import pers.roinflam.battlecorrection.init.ModMobEffects;

/**
 * 战斗修正模组主类：只放两个加载器共用的初始化，各平台入口在构造期调 {@link #init()}。
 */
public final class BattleCorrection {

    public static final Logger LOGGER = LogUtils.getLogger();

    private BattleCorrection() {
    }

    /**
     * 平台入口要先把事件转发装好再调这里，订阅类登记之后才收得到平台事件；
     * 调完再把平台注册器挂上加载器，这里碰过的注册类在那之前已经把条目都声明好了。
     */
    public static void init() {
        LOGGER.info("=======================================");
        LOGGER.info("  战斗修正模组 (Battle Correction)");
        LOGGER.info("  作者: Roinflam");
        LOGGER.info("=======================================");

        BattleBus.registerAll(Subscribers.COMMON);

        ModItems.init();
        ModAttributes.init();
        ModCreativeTabs.init();
        ModMobEffects.init();
    }
}
