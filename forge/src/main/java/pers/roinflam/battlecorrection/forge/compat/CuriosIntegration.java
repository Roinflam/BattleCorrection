package pers.roinflam.battlecorrection.forge.compat;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.compat.slots.SlotBackends;
import pers.roinflam.battlecorrection.handlers.CurioMarkTooltipHandler;
import pers.roinflam.battlecorrection.utils.LogUtil;

/**
 * Curios模组集成类（替代1.12.2的Baubles）
 * <p>
 * 只做两件事：检测 Curios 是否存在，存在时装上 {@link CuriosBackend}，注册 {@link CurioMarkValidator}（饰品栏校验器）、
 * {@link CurioMarkEvents}（两端事件）和 {@link CurioMarkTooltipHandler}（客户端）。这几个类引用了 Curios 的类，
 * 不能用 @Mod.EventBusSubscriber 自动注册，否则没装 Curios 时启动就会找不到类而崩溃。
 * <p>
 * 饰品上的属性怎么生效，全在 {@link CurioMarkEvents#onCurioAttributeModifiers} 里：
 * 不论是 Curios 自己的属性、命令追加的附加属性、还是物品上原版格式的 AttributeModifiers，
 * 都在饰品戴上时作为真正的实体属性修饰符加到身上，摘下时由 Curios 移除。
 */
public final class CuriosIntegration {

    private CuriosIntegration() {
    }

    /**
     * 检测 Curios，装了就装上饰品栏后端并注册相关事件（通用设置阶段调用）
     */
    public static void init() {
        if (ModList.get().isLoaded("curios")) {
            // 只有装了 Curios 才注册，这几个类都引用了 Curios 的类
            SlotBackends.install(new CuriosBackend());
            CurioMarkValidator.register();
            MinecraftForge.EVENT_BUS.register(CurioMarkEvents.class);
            if (FMLEnvironment.dist == Dist.CLIENT) {
                BattleBus.register(CurioMarkTooltipHandler.class);
            }
            LogUtil.info("成功检测到Curios模组，已启用饰品栏属性支持和饰品栏标记功能");
        } else {
            LogUtil.info("未检测到Curios模组，饰品栏功能将被禁用");
        }
    }
}
