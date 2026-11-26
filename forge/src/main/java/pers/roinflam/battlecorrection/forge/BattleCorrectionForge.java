package pers.roinflam.battlecorrection.forge;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import pers.roinflam.battlecorrection.BattleCorrection;
import pers.roinflam.battlecorrection.command.DamageTraceCommand;
import pers.roinflam.battlecorrection.command.ModCommands;
import pers.roinflam.battlecorrection.config.ConfigAttribute;
import pers.roinflam.battlecorrection.config.ConfigBattle;
import pers.roinflam.battlecorrection.config.ConfigTraceHud;
import pers.roinflam.battlecorrection.forge.compat.CuriosIntegration;
import pers.roinflam.battlecorrection.forge.compat.DevCurioSlotsCondition;
import pers.roinflam.battlecorrection.forge.forward.ForgeForwarding;
import pers.roinflam.battlecorrection.forge.platform.ForgePlatformRegistry;
import pers.roinflam.battlecorrection.init.ModAttributes;
import pers.roinflam.battlecorrection.trace.DamageTraceTap;
import pers.roinflam.battlecorrection.trace.TraceTap;
import pers.roinflam.battlecorrection.utils.Reference;
import pers.roinflam.battlecorrection.utils.util.MagicDamageClassifier;

import java.util.List;
import java.util.function.Supplier;

import static pers.roinflam.battlecorrection.BattleCorrection.LOGGER;

/**
 * Forge 入口。加载器无关的初始化在 {@link BattleCorrection#init()}，这里只接 Forge 自己的扩展点，
 * 外加只有 Forge 版才有的伤害追踪（配置、命令、网络包、界面）。
 */
@Mod(Reference.MOD_ID)
public final class BattleCorrectionForge {

    public BattleCorrectionForge() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        TraceTap.install(new DamageTraceTap());
        // 转发要先装好，订阅类登记之后才收得到平台事件
        ForgeForwarding.install(FMLEnvironment.dist, modEventBus);
        BattleCorrection.init();
        if (FMLEnvironment.dist.isClient()) {
            BattleCorrectionForgeClient.init(modEventBus);
        }
        ForgePlatformRegistry.attach(modEventBus);

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::clientSetup);
        modEventBus.addListener(BattleCorrectionForge::onEntityAttributeModification);
        modEventBus.addListener(BattleCorrectionForge::onConfigLoading);
        modEventBus.addListener(BattleCorrectionForge::onConfigChanged);
        ModCommands.EXTRA.add(DamageTraceCommand::register);
        MinecraftForge.EVENT_BUS.addListener(BattleCorrectionForge::onRegisterCommands);

        // 两端都要，顺序两端一致
        ForgeNetwork.register();

        // damageTrace 段由 ForgePlatform.extraBattleConfig 在建 ConfigBattle 时加进去
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, ConfigBattle.SPEC, "battlecorrection-battle.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, ConfigAttribute.SPEC, "battlecorrection-attribute.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ConfigTraceHud.SPEC, "battlecorrection-client.toml");

        LOGGER.info("战斗修正模组 - 注册完成");
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // 初始化Curios集成（在工作队列中执行，确保线程安全）
        event.enqueueWork(CuriosIntegration::init);

        // 数据包条件：开发环境给玩家默认饰品栏（配置 devCurioSlots 控制）
        event.enqueueWork(DevCurioSlotsCondition::register);

        LOGGER.info("战斗修正模组 - 通用设置完成");
    }

    private void clientSetup(final FMLClientSetupEvent event) {
        LOGGER.info("战斗修正模组 - 客户端设置完成");
    }

    private static void onConfigLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == ConfigAttribute.SPEC) {
            ConfigAttribute.onLoaded();
        }
    }

    // 加载、重载都让魔法伤害判定的缓存失效，只会为本模组的配置触发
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
        // 顺序就是以前逐条 add 的顺序
        List<Supplier<Attribute>> attributes = List.of(
                ModAttributes.MAGIC_DAMAGE, ModAttributes.ARROW_DAMAGE, ModAttributes.PROJECTILE_DAMAGE,
                ModAttributes.IMMUNE_DAMAGE, ModAttributes.IGNORE_DAMAGE, ModAttributes.REDUCED_FALL_DAMAGE,
                ModAttributes.RESTORE_HEAL, ModAttributes.BLOODTHIRSTY, ModAttributes.ALMIGHTY_BLOODTHIRSTY,
                ModAttributes.BOW_SPEED, ModAttributes.PREPARATION_SPEED, ModAttributes.JUMP_LIFT,
                ModAttributes.VANILLA_CRITICAL_HIT_DAMAGE, ModAttributes.CUSTOM_CRITICAL_CHANCE, ModAttributes.CUSTOM_CRITICAL_DAMAGE);
        for (EntityType<? extends LivingEntity> entityType : event.getTypes()) {
            for (Supplier<Attribute> attribute : attributes) {
                if (!event.has(entityType, attribute.get())) {
                    event.add(entityType, attribute.get());
                }
            }
        }

        LOGGER.info("已为所有实体类型注册 15 个自定义属性");
    }
}
