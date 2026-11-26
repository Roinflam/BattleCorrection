package pers.roinflam.battlecorrection.neoforge;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import pers.roinflam.battlecorrection.BattleCorrection;
import pers.roinflam.battlecorrection.client.BattleCorrectionClient;
import pers.roinflam.battlecorrection.command.ModCommands;
import pers.roinflam.battlecorrection.config.ConfigAttribute;
import pers.roinflam.battlecorrection.config.ConfigBattle;
import pers.roinflam.battlecorrection.init.ModAttributes;
import pers.roinflam.battlecorrection.neoforge.compat.CuriosIntegration;
import pers.roinflam.battlecorrection.neoforge.compat.DevCurioSlotsCondition;
import pers.roinflam.battlecorrection.neoforge.forward.NeoForwarding;
import pers.roinflam.battlecorrection.neoforge.network.NeoForgeNetwork;
import pers.roinflam.battlecorrection.neoforge.platform.NeoForgeClientPlatform;
import pers.roinflam.battlecorrection.neoforge.platform.NeoForgePlatformRegistry;
import pers.roinflam.battlecorrection.utils.Reference;
import pers.roinflam.battlecorrection.utils.util.MagicDamageClassifier;

import static pers.roinflam.battlecorrection.BattleCorrection.LOGGER;

/**
 * NeoForge 入口：模组总线和 {@link ModContainer} 由构造器参数传进来。
 * 加载器无关的初始化在 {@link BattleCorrection#init()}，这里只接 NeoForge 自己的扩展点。
 */
@Mod(Reference.MOD_ID)
public final class BattleCorrectionNeoForge {

    public BattleCorrectionNeoForge(IEventBus modEventBus, ModContainer container) {
        // 转发要先装好，订阅类登记之后才收得到平台事件
        NeoForwarding.install(FMLEnvironment.dist, modEventBus);
        BattleCorrection.init();
        if (FMLEnvironment.dist.isClient()) {
            NeoForgeClientPlatform.attach(modEventBus);
            BattleCorrectionClient.init();
        }
        NeoForgePlatformRegistry.attach(modEventBus);
        // 数据包条件：开发环境给玩家默认饰品栏（配置 devCurioSlots 控制）
        DevCurioSlotsCondition.register(modEventBus);

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(BattleCorrectionNeoForge::onEntityAttributeModification);
        modEventBus.addListener(BattleCorrectionNeoForge::onConfigLoading);
        modEventBus.addListener(BattleCorrectionNeoForge::onConfigChanged);
        // 两端都要，顺序两端一致
        modEventBus.addListener(NeoForgeNetwork::register);
        NeoForge.EVENT_BUS.addListener(BattleCorrectionNeoForge::onRegisterCommands);

        container.registerConfig(ModConfig.Type.COMMON, ConfigBattle.SPEC, "battlecorrection-battle.toml");
        container.registerConfig(ModConfig.Type.COMMON, ConfigAttribute.SPEC, "battlecorrection-attribute.toml");

        // 配置界面入口在客户端入口 BattleCorrectionNeoForgeClient 里登记

        LOGGER.info("战斗修正模组 - 注册完成");
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // 初始化Curios集成（在工作队列中执行，确保线程安全）
        event.enqueueWork(CuriosIntegration::init);

        LOGGER.info("战斗修正模组 - 通用设置完成");
    }

    private static void onConfigLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == ConfigAttribute.SPEC) {
            ConfigAttribute.onLoaded();
        }
    }

    // 加载、重载、卸载都让魔法伤害判定的缓存失效，只会为本模组的配置触发
    private static void onConfigChanged(ModConfigEvent event) {
        MagicDamageClassifier.invalidateCache();
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        ModCommands.register(event.getDispatcher());
    }

    /**
     * 给所有生物实体类型加上 15 个自定义属性
     */
    private static void onEntityAttributeModification(EntityAttributeModificationEvent event) {
        // 为所有生物实体添加自定义属性
        for (EntityType<? extends LivingEntity> entityType : event.getTypes()) {
            // 伤害增强属性
            if (!event.has(entityType, ModAttributes.MAGIC_DAMAGE)) {
                event.add(entityType, ModAttributes.MAGIC_DAMAGE);
            }
            if (!event.has(entityType, ModAttributes.ARROW_DAMAGE)) {
                event.add(entityType, ModAttributes.ARROW_DAMAGE);
            }
            if (!event.has(entityType, ModAttributes.PROJECTILE_DAMAGE)) {
                event.add(entityType, ModAttributes.PROJECTILE_DAMAGE);
            }

            // 防御与减伤属性
            if (!event.has(entityType, ModAttributes.IMMUNE_DAMAGE)) {
                event.add(entityType, ModAttributes.IMMUNE_DAMAGE);
            }
            if (!event.has(entityType, ModAttributes.IGNORE_DAMAGE)) {
                event.add(entityType, ModAttributes.IGNORE_DAMAGE);
            }
            if (!event.has(entityType, ModAttributes.REDUCED_FALL_DAMAGE)) {
                event.add(entityType, ModAttributes.REDUCED_FALL_DAMAGE);
            }

            // 生命恢复属性
            if (!event.has(entityType, ModAttributes.RESTORE_HEAL)) {
                event.add(entityType, ModAttributes.RESTORE_HEAL);
            }
            if (!event.has(entityType, ModAttributes.BLOODTHIRSTY)) {
                event.add(entityType, ModAttributes.BLOODTHIRSTY);
            }
            if (!event.has(entityType, ModAttributes.ALMIGHTY_BLOODTHIRSTY)) {
                event.add(entityType, ModAttributes.ALMIGHTY_BLOODTHIRSTY);
            }

            // 速度与机动性属性
            if (!event.has(entityType, ModAttributes.BOW_SPEED)) {
                event.add(entityType, ModAttributes.BOW_SPEED);
            }
            if (!event.has(entityType, ModAttributes.PREPARATION_SPEED)) {
                event.add(entityType, ModAttributes.PREPARATION_SPEED);
            }
            if (!event.has(entityType, ModAttributes.JUMP_LIFT)) {
                event.add(entityType, ModAttributes.JUMP_LIFT);
            }

            // 暴击系统属性
            if (!event.has(entityType, ModAttributes.VANILLA_CRITICAL_HIT_DAMAGE)) {
                event.add(entityType, ModAttributes.VANILLA_CRITICAL_HIT_DAMAGE);
            }
            if (!event.has(entityType, ModAttributes.CUSTOM_CRITICAL_CHANCE)) {
                event.add(entityType, ModAttributes.CUSTOM_CRITICAL_CHANCE);
            }
            if (!event.has(entityType, ModAttributes.CUSTOM_CRITICAL_DAMAGE)) {
                event.add(entityType, ModAttributes.CUSTOM_CRITICAL_DAMAGE);
            }
        }

        LOGGER.info("已为所有实体类型注册 15 个自定义属性");
    }
}
