package pers.roinflam.battlecorrection.config;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import pers.roinflam.battlecorrection.utils.util.MagicDamageClassifier;

import java.util.ArrayList;

/**
 * Cloth Config 配置界面
 * 提供游戏内可视化配置功能
 */
public class ClothConfigScreen {

    /**
     * 创建配置界面
     *
     * @param parent 父屏幕
     * @return 配置屏幕
     */
    public static Screen createConfigScreen(Screen parent) {
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("config.battlecorrection.title"))
                .setSavingRunnable(() -> {
                    // 保存配置
                    ConfigBattle.SPEC.save();
                    ConfigAttribute.SPEC.save();
                    ConfigTraceHud.SPEC.save();
                });

        ConfigEntryBuilder entryBuilder = builder.entryBuilder();

        // PVP设置
        ConfigCategory pvpCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.pvp"));

        pvpCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.pvp"),
                        ConfigBattle.PVP.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.pvp.tooltip"))
                .setSaveConsumer(ConfigBattle.PVP::set)
                .build());

        pvpCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.pvpHurtItself"),
                        ConfigBattle.PVP_HURT_ITSELF.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.pvpHurtItself.tooltip"))
                .setSaveConsumer(ConfigBattle.PVP_HURT_ITSELF::set)
                .build());

        // 战斗机制
        ConfigCategory combatCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.combat"));

        combatCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.comboCorrection"),
                        ConfigBattle.COMBO_CORRECTION.get())
                .setDefaultValue(false)
                .setTooltip(Component.translatable("config.battlecorrection.comboCorrection.tooltip"))
                .setSaveConsumer(ConfigBattle.COMBO_CORRECTION::set)
                .build());

        combatCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.attackCooldown"),
                        ConfigBattle.ATTACK_COOLDOWN.get())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("config.battlecorrection.attackCooldown.tooltip"))
                .setSaveConsumer(ConfigBattle.ATTACK_COOLDOWN::set)
                .build());

        combatCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.hurtTimeEntity"),
                        ConfigBattle.HURT_TIME_ENTITY.get())
                .setDefaultValue(0.0)
                .setMin(-0.99)
                .setTooltip(Component.translatable("config.battlecorrection.hurtTimeEntity.tooltip"))
                .setSaveConsumer(ConfigBattle.HURT_TIME_ENTITY::set)
                .build());

        combatCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.hurtTimePlayer"),
                        ConfigBattle.HURT_TIME_PLAYER.get())
                .setDefaultValue(0.0)
                .setMin(-0.99)
                .setTooltip(Component.translatable("config.battlecorrection.hurtTimePlayer.tooltip"))
                .setSaveConsumer(ConfigBattle.HURT_TIME_PLAYER::set)
                .build());

        // 玩家攻击
        ConfigCategory attackCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.attack"));

        attackCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerMeleeAttack"),
                        ConfigBattle.PLAYER_MELEE_ATTACK.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerMeleeAttack.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_MELEE_ATTACK::set)
                .build());

        attackCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerArrowAttack"),
                        ConfigBattle.PLAYER_ARROW_ATTACK.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerArrowAttack.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_ARROW_ATTACK::set)
                .build());

        attackCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerProjectileAttack"),
                        ConfigBattle.PLAYER_PROJECTILE_ATTACK.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerProjectileAttack.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_PROJECTILE_ATTACK::set)
                .build());

        attackCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerMagicAttack"),
                        ConfigBattle.PLAYER_MAGIC_ATTACK.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerMagicAttack.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_MAGIC_ATTACK::set)
                .build());

        // 玩家防御
        ConfigCategory defenseCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.defense"));

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerSuffersMelee"),
                        ConfigBattle.PLAYER_SUFFERS_MELEE.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerSuffersMelee.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_SUFFERS_MELEE::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerSuffersArrow"),
                        ConfigBattle.PLAYER_SUFFERS_ARROW.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerSuffersArrow.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_SUFFERS_ARROW::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerSuffersProjectile"),
                        ConfigBattle.PLAYER_SUFFERS_PROJECTILE.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerSuffersProjectile.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_SUFFERS_PROJECTILE::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerSuffersMagic"),
                        ConfigBattle.PLAYER_SUFFERS_MAGIC.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerSuffersMagic.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_SUFFERS_MAGIC::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerSuffersEnvironment"),
                        ConfigBattle.PLAYER_SUFFERS_ENVIRONMENT.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerSuffersEnvironment.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_SUFFERS_ENVIRONMENT::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerSuffersFall"),
                        ConfigBattle.PLAYER_SUFFERS_FALL.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerSuffersFall.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_SUFFERS_FALL::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerSuffersFire"),
                        ConfigBattle.PLAYER_SUFFERS_FIRE.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerSuffersFire.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_SUFFERS_FIRE::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerSuffersDrowning"),
                        ConfigBattle.PLAYER_SUFFERS_DROWNING.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerSuffersDrowning.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_SUFFERS_DROWNING::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerSuffersFreezing"),
                        ConfigBattle.PLAYER_SUFFERS_FREEZING.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerSuffersFreezing.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_SUFFERS_FREEZING::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerSuffersExplosion"),
                        ConfigBattle.PLAYER_SUFFERS_EXPLOSION.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerSuffersExplosion.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_SUFFERS_EXPLOSION::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerEnvironmentMinPercent"),
                        ConfigBattle.PLAYER_ENVIRONMENT_MIN_PERCENT.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setMax(1.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerEnvironmentMinPercent.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_ENVIRONMENT_MIN_PERCENT::set)
                .build());

        defenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.playerEnvironmentMinFlat"),
                        ConfigBattle.PLAYER_ENVIRONMENT_MIN_FLAT.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.playerEnvironmentMinFlat.tooltip"))
                .setSaveConsumer(ConfigBattle.PLAYER_ENVIRONMENT_MIN_FLAT::set)
                .build());

        // 实体属性
        ConfigCategory entityCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.entity"));

        entityCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.extraMaxHealth"),
                        ConfigBattle.EXTRA_MAX_HEALTH.get())
                .setDefaultValue(0.0)
                .setMin(-0.99)
                .setTooltip(Component.translatable("config.battlecorrection.extraMaxHealth.tooltip"))
                .setSaveConsumer(ConfigBattle.EXTRA_MAX_HEALTH::set)
                .build());

        // 饥饿系统
        ConfigCategory hungerCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.hunger"));

        hungerCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.extraSaturationHeal"),
                        ConfigBattle.EXTRA_SATURATION_HEAL.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.extraSaturationHeal.tooltip"))
                .setSaveConsumer(ConfigBattle.EXTRA_SATURATION_HEAL::set)
                .build());

        hungerCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.extraSaturationPercentageHeal"),
                        ConfigBattle.EXTRA_SATURATION_PERCENTAGE_HEAL.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.extraSaturationPercentageHeal.tooltip"))
                .setSaveConsumer(ConfigBattle.EXTRA_SATURATION_PERCENTAGE_HEAL::set)
                .build());

        hungerCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.extraHungerHeal"),
                        ConfigBattle.EXTRA_HUNGER_HEAL.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.extraHungerHeal.tooltip"))
                .setSaveConsumer(ConfigBattle.EXTRA_HUNGER_HEAL::set)
                .build());

        hungerCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.extraHungerPercentageHeal"),
                        ConfigBattle.EXTRA_HUNGER_PERCENTAGE_HEAL.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.extraHungerPercentageHeal.tooltip"))
                .setSaveConsumer(ConfigBattle.EXTRA_HUNGER_PERCENTAGE_HEAL::set)
                .build());

        hungerCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.hungerDamageDecay"),
                        ConfigBattle.HUNGER_DAMAGE_DECAY.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.hungerDamageDecay.tooltip"))
                .setSaveConsumer(ConfigBattle.HUNGER_DAMAGE_DECAY::set)
                .build());

        hungerCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.hungerDamageDecayLimit"),
                        ConfigBattle.HUNGER_DAMAGE_DECAY_LIMIT.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setMax(1.0)
                .setTooltip(Component.translatable("config.battlecorrection.hungerDamageDecayLimit.tooltip"))
                .setSaveConsumer(ConfigBattle.HUNGER_DAMAGE_DECAY_LIMIT::set)
                .build());

        // RPG属性 - 伤害
        ConfigCategory damageCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.damage"));

        damageCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.magicDamage"),
                        ConfigAttribute.MAGIC_DAMAGE.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.magicDamage.tooltip"))
                .setSaveConsumer(ConfigAttribute.MAGIC_DAMAGE::set)
                .build());

        damageCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.arrowDamage"),
                        ConfigAttribute.ARROW_DAMAGE.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.arrowDamage.tooltip"))
                .setSaveConsumer(ConfigAttribute.ARROW_DAMAGE::set)
                .build());

        damageCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.projectileDamage"),
                        ConfigAttribute.PROJECTILE_DAMAGE.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.projectileDamage.tooltip"))
                .setSaveConsumer(ConfigAttribute.PROJECTILE_DAMAGE::set)
                .build());

        // RPG属性 - 治疗
        ConfigCategory healingCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.healing"));

        healingCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.restoreHeal"),
                        ConfigAttribute.RESTORE_HEAL.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.restoreHeal.tooltip"))
                .setSaveConsumer(ConfigAttribute.RESTORE_HEAL::set)
                .build());

        healingCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.bloodthirsty"),
                        ConfigAttribute.BLOODTHIRSTY.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.bloodthirsty.tooltip"))
                .setSaveConsumer(ConfigAttribute.BLOODTHIRSTY::set)
                .build());

        healingCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.almightyBloodthirsty"),
                        ConfigAttribute.ALMIGHTY_BLOODTHIRSTY.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.almightyBloodthirsty.tooltip"))
                .setSaveConsumer(ConfigAttribute.ALMIGHTY_BLOODTHIRSTY::set)
                .build());

        healingCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.lifestealHealBonus"),
                        ConfigAttribute.LIFESTEAL_HEAL_BONUS.get())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("config.battlecorrection.lifestealHealBonus.tooltip"))
                .setSaveConsumer(ConfigAttribute.LIFESTEAL_HEAL_BONUS::set)
                .build());

        // RPG属性 - 防御
        ConfigCategory rpgDefenseCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.rpgDefense"));

        rpgDefenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.immuneDamage"),
                        ConfigAttribute.IMMUNE_DAMAGE.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setMax(100.0)
                .setTooltip(Component.translatable("config.battlecorrection.immuneDamage.tooltip"))
                .setSaveConsumer(ConfigAttribute.IMMUNE_DAMAGE::set)
                .build());

        rpgDefenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.ignoreDamage"),
                        ConfigAttribute.IGNORE_DAMAGE.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.ignoreDamage.tooltip"))
                .setSaveConsumer(ConfigAttribute.IGNORE_DAMAGE::set)
                .build());

        rpgDefenseCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.reducedFallDamage"),
                        ConfigAttribute.REDUCED_FALL_DAMAGE.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.reducedFallDamage.tooltip"))
                .setSaveConsumer(ConfigAttribute.REDUCED_FALL_DAMAGE::set)
                .build());

        // RPG属性 - 速度
        ConfigCategory speedCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.speed"));

        speedCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.bowSpeed"),
                        ConfigAttribute.BOW_SPEED.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.bowSpeed.tooltip"))
                .setSaveConsumer(ConfigAttribute.BOW_SPEED::set)
                .build());

        speedCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.preparationSpeed"),
                        ConfigAttribute.PREPARATION_SPEED.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.preparationSpeed.tooltip"))
                .setSaveConsumer(ConfigAttribute.PREPARATION_SPEED::set)
                .build());

        speedCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.jumpLift"),
                        ConfigAttribute.JUMP_LIFT.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.jumpLift.tooltip"))
                .setSaveConsumer(ConfigAttribute.JUMP_LIFT::set)
                .build());

        // RPG属性 - 暴击
        ConfigCategory criticalCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.critical"));

        criticalCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.vanillaCriticalHitDamage"),
                        ConfigAttribute.VANILLA_CRITICAL_HIT_DAMAGE.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.vanillaCriticalHitDamage.tooltip"))
                .setSaveConsumer(ConfigAttribute.VANILLA_CRITICAL_HIT_DAMAGE::set)
                .build());

        criticalCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.customCriticalChance"),
                        ConfigAttribute.CUSTOM_CRITICAL_CHANCE.get())
                .setDefaultValue(0.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.customCriticalChance.tooltip"))
                .setSaveConsumer(ConfigAttribute.CUSTOM_CRITICAL_CHANCE::set)
                .build());

        criticalCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.customCriticalDamage"),
                        ConfigAttribute.CUSTOM_CRITICAL_DAMAGE.get())
                .setDefaultValue(2.0)
                .setMin(1.0)
                .setTooltip(Component.translatable("config.battlecorrection.customCriticalDamage.tooltip"))
                .setSaveConsumer(ConfigAttribute.CUSTOM_CRITICAL_DAMAGE::set)
                .build());

        criticalCategory.addEntry(entryBuilder.startDoubleField(
                        Component.translatable("config.battlecorrection.criticalOverflowConversion"),
                        ConfigAttribute.CRITICAL_OVERFLOW_CONVERSION.get())
                .setDefaultValue(1.0)
                .setMin(0.0)
                .setTooltip(Component.translatable("config.battlecorrection.criticalOverflowConversion.tooltip"))
                .setSaveConsumer(ConfigAttribute.CRITICAL_OVERFLOW_CONVERSION::set)
                .build());

        // 饰品栏标记
        ConfigCategory curiosCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.curios"));

        curiosCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.curioMarkEnabled"),
                        ConfigAttribute.CURIO_MARK_ENABLED.get())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("config.battlecorrection.curioMarkEnabled.tooltip"))
                .setSaveConsumer(ConfigAttribute.CURIO_MARK_ENABLED::set)
                .build());

        // 第三方魔法识别
        ConfigCategory magicRecognitionCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.magicRecognition"));

        magicRecognitionCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.enableThirdPartyMagicRecognition"),
                        ConfigBattle.ENABLE_THIRD_PARTY_MAGIC_RECOGNITION.get())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("config.battlecorrection.enableThirdPartyMagicRecognition.tooltip"))
                .setSaveConsumer(value -> {
                    ConfigBattle.ENABLE_THIRD_PARTY_MAGIC_RECOGNITION.set(value);
                    MagicDamageClassifier.invalidateCache();
                })
                .build());

        magicRecognitionCategory.addEntry(entryBuilder.startStrList(
                        Component.translatable("config.battlecorrection.magicDamageNamespaces"),
                        new ArrayList<>(ConfigBattle.MAGIC_DAMAGE_NAMESPACES.get()))
                .setDefaultValue(ConfigBattle.DEFAULT_MAGIC_DAMAGE_NAMESPACES)
                .setTooltip(Component.translatable("config.battlecorrection.magicDamageNamespaces.tooltip"))
                .setSaveConsumer(list -> {
                    ConfigBattle.MAGIC_DAMAGE_NAMESPACES.set(list);
                    MagicDamageClassifier.invalidateCache();
                })
                .build());

        magicRecognitionCategory.addEntry(entryBuilder.startStrList(
                        Component.translatable("config.battlecorrection.magicDamageTypeWhitelist"),
                        new ArrayList<>(ConfigBattle.MAGIC_DAMAGE_TYPE_WHITELIST.get()))
                .setDefaultValue(ConfigBattle.DEFAULT_MAGIC_DAMAGE_TYPE_WHITELIST)
                .setTooltip(Component.translatable("config.battlecorrection.magicDamageTypeWhitelist.tooltip"))
                .setSaveConsumer(list -> {
                    ConfigBattle.MAGIC_DAMAGE_TYPE_WHITELIST.set(list);
                    MagicDamageClassifier.invalidateCache();
                })
                .build());

        magicRecognitionCategory.addEntry(entryBuilder.startStrList(
                        Component.translatable("config.battlecorrection.magicDamageTypeBlacklist"),
                        new ArrayList<>(ConfigBattle.MAGIC_DAMAGE_TYPE_BLACKLIST.get()))
                .setDefaultValue(ConfigBattle.DEFAULT_MAGIC_DAMAGE_TYPE_BLACKLIST)
                .setTooltip(Component.translatable("config.battlecorrection.magicDamageTypeBlacklist.tooltip"))
                .setSaveConsumer(list -> {
                    ConfigBattle.MAGIC_DAMAGE_TYPE_BLACKLIST.set(list);
                    MagicDamageClassifier.invalidateCache();
                })
                .build());

        // 调试设置
        ConfigCategory debugCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.debug"));

        debugCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.enableDetailedLogging"),
                        ConfigBattle.ENABLE_DETAILED_LOGGING.get())
                .setDefaultValue(false)
                .setTooltip(Component.translatable("config.battlecorrection.enableDetailedLogging.tooltip"))
                .setSaveConsumer(ConfigBattle.ENABLE_DETAILED_LOGGING::set)
                .build());

        debugCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.damageTraceOpOnly"),
                        ConfigBattle.DAMAGE_TRACE_OP_ONLY.get())
                .setDefaultValue(false)
                .setTooltip(Component.translatable("config.battlecorrection.damageTraceOpOnly.tooltip"))
                .setSaveConsumer(ConfigBattle.DAMAGE_TRACE_OP_ONLY::set)
                .build());

        debugCategory.addEntry(entryBuilder.startIntField(
                        Component.translatable("config.battlecorrection.damageTraceMaxMinutes"),
                        ConfigBattle.DAMAGE_TRACE_MAX_MINUTES.get())
                .setDefaultValue(10)
                .setMin(1)
                .setMax(120)
                .setTooltip(Component.translatable("config.battlecorrection.damageTraceMaxMinutes.tooltip"))
                .setSaveConsumer(ConfigBattle.DAMAGE_TRACE_MAX_MINUTES::set)
                .build());

        debugCategory.addEntry(entryBuilder.startIntField(
                        Component.translatable("config.battlecorrection.damageTraceMergeTicks"),
                        ConfigBattle.DAMAGE_TRACE_MERGE_TICKS.get())
                .setDefaultValue(1)
                .setMin(0)
                .setMax(20)
                .setTooltip(Component.translatable("config.battlecorrection.damageTraceMergeTicks.tooltip"))
                .setSaveConsumer(ConfigBattle.DAMAGE_TRACE_MERGE_TICKS::set)
                .build());

        debugCategory.addEntry(entryBuilder.startIntField(
                        Component.translatable("config.battlecorrection.damageTraceMaxDepth"),
                        ConfigBattle.DAMAGE_TRACE_MAX_DEPTH.get())
                .setDefaultValue(8)
                .setMin(1)
                .setMax(32)
                .setTooltip(Component.translatable("config.battlecorrection.damageTraceMaxDepth.tooltip"))
                .setSaveConsumer(ConfigBattle.DAMAGE_TRACE_MAX_DEPTH::set)
                .build());

        ConfigCategory traceCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.damageTrace"));

        traceCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.damageTracePanel"),
                        ConfigTraceHud.ENABLED.get())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("config.battlecorrection.damageTracePanel.tooltip"))
                .setSaveConsumer(ConfigTraceHud.ENABLED::set)
                .build());

        traceCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.damageTraceCurrentOnly"),
                        ConfigTraceHud.CURRENT_ATTACK_ONLY.get())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("config.battlecorrection.damageTraceCurrentOnly.tooltip"))
                .setSaveConsumer(ConfigTraceHud.CURRENT_ATTACK_ONLY::set)
                .build());

        traceCategory.addEntry(entryBuilder.startEnumSelector(
                        Component.translatable("config.battlecorrection.damageTracePanelAnchor"),
                        ConfigTraceHud.Anchor.class, ConfigTraceHud.ANCHOR.get())
                .setDefaultValue(ConfigTraceHud.Anchor.MIDDLE_RIGHT)
                .setEnumNameProvider(a -> Component.translatable("config.battlecorrection.damageTracePanelAnchor."
                        + a.name().toLowerCase(java.util.Locale.ROOT)))
                .setTooltip(Component.translatable("config.battlecorrection.damageTracePanelAnchor.tooltip"))
                .setSaveConsumer(ConfigTraceHud.ANCHOR::set)
                .build());

        traceCategory.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("config.battlecorrection.damageTracePanelLines"),
                        ConfigTraceHud.LINES.get(), 1, 10)
                .setDefaultValue(5)
                .setTooltip(Component.translatable("config.battlecorrection.damageTracePanelLines.tooltip"))
                .setSaveConsumer(ConfigTraceHud.LINES::set)
                .build());

        traceCategory.addEntry(entryBuilder.startIntField(
                        Component.translatable("config.battlecorrection.damageTracePanelOffsetX"),
                        ConfigTraceHud.OFFSET_X.get())
                .setDefaultValue(4)
                .setMin(0)
                .setMax(1000)
                .setTooltip(Component.translatable("config.battlecorrection.damageTracePanelOffsetX.tooltip"))
                .setSaveConsumer(ConfigTraceHud.OFFSET_X::set)
                .build());

        traceCategory.addEntry(entryBuilder.startIntField(
                        Component.translatable("config.battlecorrection.damageTracePanelOffsetY"),
                        ConfigTraceHud.OFFSET_Y.get())
                .setDefaultValue(0)
                .setMin(-1000)
                .setMax(1000)
                .setTooltip(Component.translatable("config.battlecorrection.damageTracePanelOffsetY.tooltip"))
                .setSaveConsumer(ConfigTraceHud.OFFSET_Y::set)
                .build());

        return builder.build();
    }
}
