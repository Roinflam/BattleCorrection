package pers.roinflam.battlecorrection.event;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.network.chat.Component;
import pers.roinflam.battlecorrection.config.ConfigBattle;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.TraceMath;
import pers.roinflam.battlecorrection.utils.LogUtil;
import pers.roinflam.battlecorrection.utils.Reference;
import pers.roinflam.battlecorrection.utils.util.EntityLivingUtil;
import pers.roinflam.battlecorrection.utils.util.MagicDamageClassifier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * 伤害事件监听器
 * 处理连击修正和全局伤害倍率
 * <p>
 * 全局倍率分两层：近战/远程（箭矢、弹射物）按伤害的投递方式判定，是基础层，始终生效；
 * 魔法由 {@link MagicDamageClassifier} 判定，是独立层，在基础层之上再乘一次。
 * 例如玩家的火球 = 弹射物倍率 × 魔法倍率，玩家亲手打出的射线法术 = 近战倍率 × 魔法倍率。
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public class DamageEventListener {

    /**
     * 连击修正的最低倍率：再怎么没蓄力也至少保留一半伤害
     */
    private static final float MIN_COMBO_MODIFIER = 0.5F;

    /**
     * 处理受伤事件 - 连击修正
     * <p>
     * 只对玩家真正的近战挥砍生效，伤害乘以 max(挥砍时的蓄力, 0.5)。
     * 蓄力值取自挥砍发生那一刻（见 {@link EntityLivingUtil#getSwingStrength}）：
     * 原版在调用 hurt() 之前就把蓄力清零了，在这里直接读蓄力永远是 0。
     * 荆棘反伤、模组技能等不经过原版挥砍流程的伤害不做修正。
     * <p>
     * 优先级 NORMAL：排在固定伤害加成（HIGH）之后，和暴击倍率同一层（都是乘法，先后不影响结果）。
     *
     * @param evt 生物受伤事件（护甲计算之前触发）
     */
    @SubscribeEvent
    public static void onLivingHurt(@Nonnull LivingHurtEvent evt) {
        if (evt.getEntity().level().isClientSide() || !ConfigBattle.COMBO_CORRECTION.get()) {
            return;
        }
        if (!(evt.getSource().getDirectEntity() instanceof Player attacker)) {
            return;
        }

        float attackStrength = EntityLivingUtil.getSwingStrength(attacker);
        if (attackStrength < 0) {
            // 本刻没有真正的挥砍
            return;
        }

        float modifier = Math.max(attackStrength, MIN_COMBO_MODIFIER);
        if (modifier >= 1.0F) {
            return;
        }

        float originalDamage = evt.getAmount();
        float newDamage = originalDamage * modifier;
        if (DamageTracer.active) {
            DamageTracer.note(evt.getEntity(), Component.translatable("battlecorrection.trace.subj.combo_correction",
                    TraceMath.fmt(attackStrength * 100F)), modifier, List.of(Component.translatable("config.battlecorrection.comboCorrection")));
        }
        evt.setAmount(newDamage);

        if (LogUtil.isDetailed()) {
            LogUtil.debugDamage("连击修正", attacker.getName().getString(),
                    evt.getEntity().getName().getString(),
                    originalDamage, newDamage,
                    String.format("攻击蓄力: %.2f%%, 伤害倍率: %.2fx", attackStrength * 100, modifier));
        }
    }

    /**
     * 处理伤害事件 - 应用全局伤害倍率和饥饿衰减
     * <p>
     * 倍率结算顺序：基础层（玩家近战/箭矢/弹射物）→ 魔法层（玩家魔法）→ 饥饿衰减
     * → 承受基础层（玩家承受近战/箭矢/弹射物）→ 承受魔法层（玩家承受魔法）。
     * 全是乘法，先后顺序不影响结果。
     *
     * @param evt 生物伤害事件（护甲计算之后触发）
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDamage(@Nonnull LivingDamageEvent evt) {
        if (evt.getEntity().level().isClientSide()) {
            return;
        }

        DamageSource damageSource = evt.getSource();

        // 跳过无视无敌的伤害
        if (damageSource.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }

        // 玩家承受的环境伤害：背后没有活物攻击者，单独结算，不走下面按攻击者分的倍率
        if (evt.getEntity() instanceof Player && isEnvironmental(damageSource)) {
            applyEnvironmentMultiplier(evt, damageSource);
            return;
        }

        @Nullable Entity trueSource = damageSource.getEntity();
        @Nullable Entity immediateSource = damageSource.getDirectEntity();
        if (trueSource == null || immediateSource == null) {
            return;
        }

        float originalDamage = evt.getAmount();
        float finalDamage = originalDamage;

        // 只有开了详细日志才收集原因文本，关闭时不产生任何临时字符串
        @Nullable StringBuilder modificationReason = LogUtil.isDetailed() ? new StringBuilder() : null;

        // 魔法判定（见 MagicDamageClassifier：原版规则 + 第三方规则）；魔法是独立层，不影响下面的基础层判定
        boolean isMagicDamage = MagicDamageClassifier.isMagic(damageSource);
        LivingEntity victim = evt.getEntity();

        // 基础层：按投递方式判定近战 / 箭矢 / 弹射物，魔法与否都照常生效
        if (immediateSource instanceof Player) {
            // 玩家近战攻击（含玩家亲手打出的射线/触碰法术）
            float multiplier = ConfigBattle.PLAYER_MELEE_ATTACK.get().floatValue();
            DamageTracer.noteConfig(victim, "playerMeleeAttack", multiplier);
            finalDamage *= multiplier;
            appendReason(modificationReason, "玩家近战倍率", multiplier);
        } else if (!immediateSource.equals(trueSource) && trueSource instanceof Player) {
            // 玩家远程攻击（含法术弹射物）
            if (immediateSource instanceof AbstractArrow) {
                float multiplier = ConfigBattle.PLAYER_ARROW_ATTACK.get().floatValue();
                DamageTracer.noteConfig(victim, "playerArrowAttack", multiplier);
                finalDamage *= multiplier;
                appendReason(modificationReason, "玩家箭矢倍率", multiplier);
            } else if (immediateSource instanceof Projectile) {
                float multiplier = ConfigBattle.PLAYER_PROJECTILE_ATTACK.get().floatValue();
                DamageTracer.noteConfig(victim, "playerProjectileAttack", multiplier);
                finalDamage *= multiplier;
                appendReason(modificationReason, "玩家弹射物倍率", multiplier);
            }
        }

        // 魔法层：在基础层之上独立叠乘
        if ((immediateSource instanceof Player || trueSource instanceof Player) && isMagicDamage) {
            float multiplier = ConfigBattle.PLAYER_MAGIC_ATTACK.get().floatValue();
            DamageTracer.noteConfig(victim, "playerMagicAttack", multiplier);
            finalDamage *= multiplier;
            appendReason(modificationReason, "玩家魔法倍率", multiplier);
        }

        // 饥饿伤害衰减
        if (trueSource instanceof Player player) {
            float hungerDecay = ConfigBattle.HUNGER_DAMAGE_DECAY.get().floatValue();
            if (hungerDecay > 0) {
                int foodLevel = player.getFoodData().getFoodLevel();
                float hungerDecayLimit = ConfigBattle.HUNGER_DAMAGE_DECAY_LIMIT.get().floatValue();
                // 上限为 0 表示不设上限（最多把伤害减到 0），与配置说明一致
                float decayCap = hungerDecayLimit > 0 ? hungerDecayLimit : 1.0F;
                float hungerPenalty = (20 - foodLevel) * hungerDecay;
                float hungerMultiplier = 1 - Math.min(hungerPenalty, decayCap);
                if (DamageTracer.active && hungerMultiplier != 1F) {
                    DamageTracer.note(victim, Component.translatable("battlecorrection.trace.subj.hunger_decay", foodLevel), hungerMultiplier,
                            List.of(Component.translatable("config.battlecorrection.hungerDamageDecay")));
                }
                finalDamage *= hungerMultiplier;

                if (modificationReason != null && hungerMultiplier < 1) {
                    modificationReason.append(String.format(", 饥饿衰减: %.2fx (饥饿值: %d)",
                            hungerMultiplier, foodLevel));
                }
            }
        }

        // 玩家承受伤害倍率：同样是基础层（近战 / 箭矢 / 弹射物）始终生效，魔法层独立叠乘
        if (evt.getEntity() instanceof Player) {
            if (immediateSource.equals(trueSource)) {
                float multiplier = ConfigBattle.PLAYER_SUFFERS_MELEE.get().floatValue();
                DamageTracer.noteConfig(victim, "playerSuffersMelee", multiplier);
                finalDamage *= multiplier;
                appendReason(modificationReason, "玩家承受近战倍率", multiplier);
            } else {
                if (immediateSource instanceof AbstractArrow) {
                    float multiplier = ConfigBattle.PLAYER_SUFFERS_ARROW.get().floatValue();
                    DamageTracer.noteConfig(victim, "playerSuffersArrow", multiplier);
                    finalDamage *= multiplier;
                    appendReason(modificationReason, "玩家承受箭矢倍率", multiplier);
                } else if (immediateSource instanceof Projectile) {
                    float multiplier = ConfigBattle.PLAYER_SUFFERS_PROJECTILE.get().floatValue();
                    DamageTracer.noteConfig(victim, "playerSuffersProjectile", multiplier);
                    finalDamage *= multiplier;
                    appendReason(modificationReason, "玩家承受弹射物倍率", multiplier);
                }
            }
            if (isMagicDamage) {
                float multiplier = ConfigBattle.PLAYER_SUFFERS_MAGIC.get().floatValue();
                DamageTracer.noteConfig(victim, "playerSuffersMagic", multiplier);
                finalDamage *= multiplier;
                appendReason(modificationReason, "玩家承受魔法倍率", multiplier);
            }
        }

        if (finalDamage == originalDamage && DamageTracer.active) {
            DamageTracer.dropNotes(victim);
        }
        if (finalDamage != originalDamage) {
            evt.setAmount(finalDamage);
            if (modificationReason != null) {
                LogUtil.debugDamage("全局伤害调整",
                        trueSource.getName().getString(),
                        evt.getEntity().getName().getString(),
                        originalDamage, finalDamage,
                        modificationReason.toString());
            }
        }
    }

    /**
     * 是否环境伤害：伤害背后没有活物攻击者，也不是发射器之类打出来的弹射物。
     * 摔落、火焰、岩浆、溺水、窒息、中毒/凋零效果、无主 TNT 都算；
     * 坠落方块、闪电的"来源实体"是它们自己（不是活物），同样算环境。
     */
    private static boolean isEnvironmental(@Nonnull DamageSource source) {
        return !(source.getEntity() instanceof LivingEntity) && !(source.getDirectEntity() instanceof Projectile);
    }

    /**
     * 玩家承受环境伤害倍率：总倍率 × 命中的类别倍率（火焰、爆炸可能同时命中），
     * 再用「最大生命百分比 / 固定值取较大者」做下限。倍率全是 1 且下限为 0 时不动伤害；
     * 调用方已经排除了无视无敌的伤害（虚空、/kill）。
     */
    private static void applyEnvironmentMultiplier(@Nonnull LivingDamageEvent evt, @Nonnull DamageSource source) {
        float multiplier = ConfigBattle.PLAYER_SUFFERS_ENVIRONMENT.get().floatValue();
        if (source.is(DamageTypeTags.IS_FALL)) {
            multiplier *= ConfigBattle.PLAYER_SUFFERS_FALL.get().floatValue();
        }
        if (source.is(DamageTypeTags.IS_FIRE)) {
            multiplier *= ConfigBattle.PLAYER_SUFFERS_FIRE.get().floatValue();
        }
        if (source.is(DamageTypeTags.IS_DROWNING)) {
            multiplier *= ConfigBattle.PLAYER_SUFFERS_DROWNING.get().floatValue();
        }
        if (source.is(DamageTypeTags.IS_FREEZING)) {
            multiplier *= ConfigBattle.PLAYER_SUFFERS_FREEZING.get().floatValue();
        }
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            multiplier *= ConfigBattle.PLAYER_SUFFERS_EXPLOSION.get().floatValue();
        }

        // 下限：最大生命百分比与固定值取较大者，在倍率之后兜底
        float minPercent = ConfigBattle.PLAYER_ENVIRONMENT_MIN_PERCENT.get().floatValue();
        float minFlat = ConfigBattle.PLAYER_ENVIRONMENT_MIN_FLAT.get().floatValue();
        // 倍率为 0 表示免疫，不再套下限
        float floor = multiplier > 0 ? Math.max(evt.getEntity().getMaxHealth() * minPercent, minFlat) : 0.0F;

        float originalDamage = evt.getAmount();
        float newDamage = Math.max(originalDamage * multiplier, floor);
        if (newDamage == originalDamage) {
            return;
        }
        if (DamageTracer.active) {
            LivingEntity victim = evt.getEntity();
            DamageTracer.noteConfig(victim, "playerSuffersEnvironment", ConfigBattle.PLAYER_SUFFERS_ENVIRONMENT.get().floatValue());
            String[] keys = {"playerSuffersFall", "playerSuffersFire", "playerSuffersDrowning", "playerSuffersFreezing", "playerSuffersExplosion"};
            boolean[] hit = {source.is(DamageTypeTags.IS_FALL), source.is(DamageTypeTags.IS_FIRE), source.is(DamageTypeTags.IS_DROWNING),
                    source.is(DamageTypeTags.IS_FREEZING), source.is(DamageTypeTags.IS_EXPLOSION)};
            float[] values = {ConfigBattle.PLAYER_SUFFERS_FALL.get().floatValue(), ConfigBattle.PLAYER_SUFFERS_FIRE.get().floatValue(),
                    ConfigBattle.PLAYER_SUFFERS_DROWNING.get().floatValue(), ConfigBattle.PLAYER_SUFFERS_FREEZING.get().floatValue(),
                    ConfigBattle.PLAYER_SUFFERS_EXPLOSION.get().floatValue()};
            for (int i = 0; i < keys.length; i++) {
                if (hit[i]) {
                    DamageTracer.noteConfig(victim, keys[i], values[i]);
                }
            }
            if (newDamage > originalDamage * multiplier) {
                DamageTracer.noteSet(victim, Component.translatable("battlecorrection.trace.subj.env_floor"),
                        Component.translatable("battlecorrection.trace.step.env_floor", TraceMath.fmt(newDamage)), newDamage,
                        List.of(Component.translatable("config.battlecorrection.playerEnvironmentMinPercent"),
                                Component.translatable("config.battlecorrection.playerEnvironmentMinFlat")));
            }
        }
        evt.setAmount(newDamage);

        if (LogUtil.isDetailed()) {
            LogUtil.debugDamage("环境伤害调整", source.type().msgId(),
                    evt.getEntity().getName().getString(),
                    originalDamage, newDamage,
                    String.format("玩家承受环境伤害倍率: %.2fx, 下限: %.2f", multiplier, floor));
        }
    }

    /**
     * 往日志原因里追加一条倍率说明（未开启详细日志时 builder 为 null，直接跳过）
     *
     * @param builder    原因文本，未开启详细日志时为 null
     * @param name       倍率名称
     * @param multiplier 倍率数值
     */
    private static void appendReason(@Nullable StringBuilder builder, @Nonnull String name, float multiplier) {
        if (builder == null) {
            return;
        }
        if (builder.length() > 0) {
            builder.append(", ");
        }
        builder.append(String.format("%s: %.2fx", name, multiplier));
    }
}
