package pers.roinflam.battlecorrection.trace.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.common.capabilities.Capability;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.TraceMath;
import pers.roinflam.battlecorrection.trace.TracePhase;
import pers.roinflam.battlecorrection.trace.TraceSources;
import pers.roinflam.battlecorrection.trace.TraceStep;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 拔刀剑（SlashBlade Resharped）。算伤害的地方有三处，公式照 1.9.65 反编译出来的写：
 * <ul>
 *     <li>普通斩和斩击类 SA：AttackHelper.calculateTotalDamage，(攻击力 + 横扫 + 评价 + 附魔) × 招式倍率 × 拔刀剑伤害属性 × 配置，再乘暴击</li>
 *     <li>次元斩这类斩击实体：AttackManager.areaAttack，(实体伤害 + 力量×0.1) × 攻击力 + 评价，再乘同样三项</li>
 *     <li>幻影剑、驱动斩：实体自己的 onHitEntity，各有各的算法，在 hurt 开头按实体认</li>
 * </ul>
 */
public final class SlashBladeTrace {

    private static final String NS = "slashblade";
    private static final String P = "mods.flammpfeil.slashblade.";
    private static final String HELPER = P + "util.AttackHelper";
    private static final String MANAGER = P + "util.AttackManager";
    private static final String CONFIG = P + "SlashBladeConfig";
    private static final String ITEM = P + "item.ItemSlashBlade";
    private static final String SLASH_EFFECT = P + "entity.EntitySlashEffect";
    private static final String DRIVE = P + "entity.EntityDrive";
    private static final String SUMMONED = P + "entity.EntityAbstractSummonedSword";
    private static final String RANK_CAP = P + "capability.concentrationrank.ConcentrationRankCapabilityProvider";
    private static final String ATTRS = P + "registry.ModAttributes";
    /**
     * 原版 Item.BASE_ATTACK_DAMAGE_UUID，刀的攻击力修饰符用的就是它
     */
    private static final String WEAPON_UUID = "cb3f55d3-645c-4f38-a497-9c13a33db5cf";

    private static final ThreadLocal<Area> AREA = new ThreadLocal<>();

    private record Area(Entity owner, float comboRatio) {
    }

    private SlashBladeTrace() {
    }

    // ---------------------------------------------------------------- 普通斩、斩击类 SA

    public static void melee(@Nonnull LivingEntity attacker, @Nonnull Entity target, float comboRatio, double result) {
        if (attacker.level().isClientSide) {
            return;
        }
        DamageTracer.Crit crit = DamageTracer.takeCrit();
        if (!DamageTracer.wants(attacker, target)) {
            return;
        }
        ItemStack blade = attacker.getMainHandItem();
        Component action = action(attacker, blade, null);
        List<TraceStep> steps = new ArrayList<>();
        float v = attackSteps(attacker, blade, steps);

        float sweep = Refl.num(Refl.callStatic(HELPER, "getSweepingBonus", attacker), 0F);
        if (sweep != 0F) {
            int lv = EnchantmentHelper.getEnchantmentLevel(Enchantments.SWEEPING_EDGE, attacker);
            steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, plain(Enchantments.SWEEPING_EDGE.getFullname(Math.max(lv, 1))),
                    ModTraces.tr("blade.sweep", TraceMath.signed(sweep)), v, v + sweep,
                    List.of(ModTraces.tr("blade.sweep_hover")), null));
            v += sweep;
        }
        v = rankStep(attacker, v, steps);
        float ench = Refl.num(Refl.callStatic(HELPER, "getEnchantmentBonus", attacker, target), 0F);
        if (ench != 0F) {
            MobType type = target instanceof LivingEntity l ? l.getMobType() : MobType.UNDEFINED;
            steps.add(TraceMath.enchantStep(blade, type, v, v + ench, TraceMath.enchantBonusLines(blade, type))
                    .at(TracePhase.SLASHBLADE.title(), Component.empty()));
            v += ench;
        }
        v = scaleSteps(attacker, action, comboRatio, v, steps);
        if (crit != null) {
            for (TraceStep s : crit.changes()) {
                // 没暴击时改倍率不起作用，和原版那条路一样不列
                if (crit.step() == null && DamageTracer.isCritModifierStep(s)) {
                    continue;
                }
                steps.add(new TraceStep(s.kind(), s.who(), s.what(), v, v, s.hover(), s.phase(), s.tag(), 0, s.mod()));
            }
            if (crit.step() != null) {
                float after = v * crit.mod();
                steps.add(ModTraces.row(crit.step().kind(), TracePhase.SLASHBLADE, crit.step().who(), crit.step().what(), v, after,
                        crit.step().hover(), null));
                v = after;
            }
        }
        float total = (float) result;
        if (!TraceMath.close(v, total)) {
            steps.add(ModTraces.row(TraceStep.Kind.UNKNOWN, TracePhase.SLASHBLADE, ModTraces.modName(NS),
                    ModTraces.tr("blade.residual", TraceMath.fmt(total - v)), v, total, List.of(ModTraces.tr("blade.residual_hover")), null));
        }
        DamageTracer.offer(target, new DamageTracer.Breakdown(source(attacker, blade, action), null, total, steps));
    }

    // ---------------------------------------------------------------- 次元斩这类斩击实体

    public static void areaStart(@Nonnull Entity owner, float comboRatio) {
        AREA.set(new Area(owner, comboRatio));
    }

    public static void areaEnd() {
        AREA.remove();
    }

    public static void attackWith(@Nonnull DamageSource src, float amount, @Nonnull Entity target) {
        Entity direct = src.getDirectEntity();
        Entity owner = src.getEntity();
        if (direct == null || direct.level().isClientSide || !DamageTracer.wants(owner, target)) {
            return;
        }
        Area area = AREA.get();
        List<TraceStep> steps = new ArrayList<>();
        Component name = TraceSources.entityName(direct);
        LivingEntity living = owner instanceof LivingEntity l ? l : null;
        ItemStack blade = living != null ? living.getMainHandItem() : ItemStack.EMPTY;
        Component action = living != null ? action(living, blade, direct) : name;
        Object dmg = Refl.call(direct, "getDamage");
        if (area == null || area.owner() != direct || living == null || !(dmg instanceof Number)) {
            // 不是 areaAttack 里按统一公式算的，只能报一个总数
            steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, name,
                    ModTraces.tr("blade.inner", TraceMath.fmt(amount)), 0F, amount, List.of(ModTraces.tr("blade.inner_hover")), NS));
            DamageTracer.offer(target, new DamageTracer.Breakdown(source(living, blade, action), null, amount, steps));
            return;
        }
        float v = ((Number) dmg).floatValue();
        steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, name,
                ModTraces.tr("blade.entity_base", TraceMath.fmt(v)), 0F, v, List.of(), NS));
        if (!Refl.isA(direct, SLASH_EFFECT)) {
            int power = blade.getEnchantmentLevel(Enchantments.POWER_ARROWS);
            if (power > 0) {
                float add = power * 0.1F;
                steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, plain(Enchantments.POWER_ARROWS.getFullname(power)),
                        Component.translatable("battlecorrection.trace.op.add", TraceMath.signed(add)), v, v + add, List.of(), null));
                v += add;
            }
        }
        v = attackTimes(living, v, steps);
        v = rankStep(living, v, steps);
        v = scaleSteps(living, action, area.comboRatio(), v, steps);
        if (!TraceMath.close(v, amount)) {
            steps.add(ModTraces.row(TraceStep.Kind.UNKNOWN, TracePhase.SLASHBLADE, ModTraces.modName(NS),
                    ModTraces.tr("blade.residual", TraceMath.fmt(amount - v)), v, amount, List.of(ModTraces.tr("blade.residual_hover")), null));
        }
        DamageTracer.offer(target, new DamageTracer.Breakdown(source(living, blade, action), null, amount, steps));
    }

    // ---------------------------------------------------------------- 幻影剑、驱动斩

    @Nullable
    static DamageTracer.Breakdown describe(@Nonnull DamageSource src, @Nonnull LivingEntity victim, float amount) {
        Entity direct = src.getDirectEntity();
        if (direct == null || Refl.cls(SUMMONED) == null) {
            return null;
        }
        boolean drive = Refl.isA(direct, DRIVE);
        if (!drive && !Refl.isA(direct, SUMMONED)) {
            return null;
        }
        Object dmg = Refl.call(direct, "getDamage");
        if (!(dmg instanceof Number n)) {
            return null;
        }
        LivingEntity living = src.getEntity() instanceof LivingEntity l ? l : null;
        ItemStack blade = living != null ? living.getMainHandItem() : ItemStack.EMPTY;
        Component name = TraceSources.entityName(direct);
        List<TraceStep> steps = new ArrayList<>();
        float v;
        if (drive) {
            v = n.floatValue();
            steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, name,
                    ModTraces.tr("blade.entity_base", TraceMath.fmt(v)), 0F, v, List.of(), NS));
            if (living != null) {
                v = attackTimes(living, v, steps);
                v = rankStep(living, v, steps);
                v = scaleSteps(living, name, 1F, v, steps);
            }
        } else {
            v = Mth.ceil(n.doubleValue());
            steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, name,
                    ModTraces.tr("blade.summoned_base", TraceMath.fmt(v)), 0F, v,
                    List.of(ModTraces.tr("blade.summoned_hover", TraceMath.fmt(n.doubleValue()))), NS));
            if (living != null) {
                float scale = scale(living) * config();
                // 暴击的幻影剑在乘倍率之前随机加一个整数
                float beforeScale = scale != 0F ? amount / scale : amount;
                float extra = Math.round(beforeScale) - v;
                if (extra > 0F && TraceMath.close(Math.round(beforeScale), beforeScale)) {
                    steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, ModTraces.tr("blade.crit_random_who"),
                            Component.translatable("battlecorrection.trace.op.add", TraceMath.signed(extra)), v, v + extra,
                            List.of(ModTraces.tr("blade.crit_random_hover")), null));
                    v += extra;
                }
                v = scaleSteps(living, name, 1F, v, steps);
            }
        }
        if (drive && !TraceMath.close(v, amount) && amount > v && amount - v < Math.max(2F, v)) {
            steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, ModTraces.tr("blade.crit_random_who"),
                    Component.translatable("battlecorrection.trace.op.add", TraceMath.signed(amount - v)), v, amount,
                    List.of(ModTraces.tr("blade.crit_random_hover")), null));
            v = amount;
        }
        return new DamageTracer.Breakdown(source(living, blade, name), null, v, steps);
    }

    // ---------------------------------------------------------------- 各项

    /**
     * 攻击力属性拆成行；刀自己的那条修饰符再拆成「刀的攻击力 + 锻造加成 + 附属改的」
     */
    private static float attackSteps(@Nonnull LivingEntity attacker, @Nonnull ItemStack blade, @Nonnull List<TraceStep> out) {
        List<TraceStep> attr = TraceMath.attributeSteps(attacker, Attributes.ATTACK_DAMAGE,
                Component.translatable("battlecorrection.trace.subj.base_attack"));
        Object state = state(blade);
        for (TraceStep s : attr) {
            if (state != null && s.hover().size() >= 2 && s.hover().get(1).getString().equalsIgnoreCase(WEAPON_UUID)) {
                splitWeapon(blade, state, s, out);
            } else {
                out.add(s.at(TracePhase.SLASHBLADE.title(), Component.empty()));
            }
        }
        float total = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
        return out.isEmpty() ? total : out.get(out.size() - 1).after();
    }

    private static void splitWeapon(@Nonnull ItemStack blade, @Nonnull Object state, @Nonnull TraceStep s, @Nonnull List<TraceStep> out) {
        float base = Refl.num(Refl.call(state, "getBaseAttackModifier"), Float.NaN);
        int refine = (int) Refl.num(Refl.call(state, "getRefine"), 0F);
        int kills = (int) Refl.num(Refl.call(state, "getKillCount"), 0F);
        boolean broken = Boolean.TRUE.equals(Refl.call(state, "isBroken"));
        Component name = blade.getHoverName().copy();
        List<Component> hover = List.of(ModTraces.tr("blade.state_hover", refine, kills));
        float before = s.before();
        float amount = s.delta();
        if (Float.isNaN(base)) {
            out.add(s.at(TracePhase.SLASHBLADE.title(), Component.empty()));
            return;
        }
        float v = before;
        if (broken) {
            out.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, ModTraces.tr("blade.broken_who", name),
                    Component.translatable("battlecorrection.trace.op.add", TraceMath.signed(amount)), v, v + amount, hover, NS));
            return;
        }
        out.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, name,
                ModTraces.tr("blade.blade_attack", TraceMath.fmt(base)), v, v + base - 1F, hover, NS));
        v += base - 1F;
        // 锻造系数：带 FIERCEREDGE 标记的刀是 0.1，其余 0.05；看哪个和修饰符的实际值对得上
        float amp05 = (1F - 1F / (1F + 0.05F * refine)) * base;
        float amp10 = (1F - 1F / (1F + 0.1F * refine)) * base;
        float amp = Math.abs(base + amp10 - 1F - amount) < Math.abs(base + amp05 - 1F - amount) ? amp10 : amp05;
        if (refine > 0 && amp != 0F) {
            out.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, ModTraces.tr("blade.refine_who", refine),
                    Component.translatable("battlecorrection.trace.op.add", TraceMath.signed(amp)), v, v + amp,
                    List.of(ModTraces.tr("blade.refine_hover", amp == amp10 ? "0.1" : "0.05")), NS));
            v += amp;
        }
        float end = before + amount;
        if (!TraceMath.close(v, end)) {
            out.add(ModTraces.row(TraceStep.Kind.MOD, TracePhase.SLASHBLADE, ModTraces.tr("blade.addon_who"),
                    Component.translatable("battlecorrection.trace.op.add", TraceMath.signed(end - v)), v, end,
                    List.of(ModTraces.tr("blade.addon_hover")), null));
        }
    }

    private static float attackTimes(@Nonnull LivingEntity living, float v, @Nonnull List<TraceStep> out) {
        float atk = (float) living.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (atk != 1F) {
            out.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, ModTraces.tr("blade.attack_who", TraceMath.fmt(atk)),
                    TraceMath.times(atk), v, v * atk, List.of(ModTraces.tr("blade.attack_hover")), null));
        }
        return v * atk;
    }

    private static float rankStep(@Nonnull LivingEntity attacker, float v, @Nonnull List<TraceStep> out) {
        float rank = Refl.num(Refl.callStatic(HELPER, "getRankBonus", attacker), 0F);
        if (rank == 0F) {
            return v;
        }
        out.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, ModTraces.tr("blade.rank_who", rankName(attacker)),
                Component.translatable("battlecorrection.trace.op.add", TraceMath.signed(rank)), v, v + rank,
                List.of(ModTraces.tr("blade.rank_hover")), NS));
        return v + rank;
    }

    private static float scaleSteps(@Nonnull LivingEntity attacker, @Nonnull Component action, float comboRatio, float v,
                                    @Nonnull List<TraceStep> out) {
        if (comboRatio != 1F) {
            out.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, action, ModTraces.tr("blade.combo", TraceMath.fmt(comboRatio)),
                    v, v * comboRatio, List.of(ModTraces.tr("blade.combo_hover")), NS));
            v *= comboRatio;
        }
        float scale = scale(attacker);
        if (scale != 1F) {
            Object attr = Refl.callStatic(ATTRS, "getSlashBladeDamage");
            Component who = attr instanceof Attribute a ? Component.translatable(a.getDescriptionId()) : ModTraces.tr("blade.scale_who");
            out.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SLASHBLADE, who, TraceMath.times(scale), v, v * scale,
                    List.of(ModTraces.tr("blade.scale_hover")), NS));
            v *= scale;
        }
        float cfg = config();
        if (cfg != 1F) {
            out.add(ModTraces.row(TraceStep.Kind.MOD, TracePhase.SLASHBLADE, ModTraces.tr("blade.config_who"), TraceMath.times(cfg), v, v * cfg,
                    List.of(ModTraces.tr("blade.config_hover")), NS));
            v *= cfg;
        }
        return v;
    }

    private static float scale(@Nonnull LivingEntity living) {
        return Refl.num(Refl.callStatic(MANAGER, "getSlashBladeDamageScale", living), 1F);
    }

    private static float config() {
        return Refl.config(CONFIG, "SLASHBLADE_DAMAGE_MULTIPLIER", 1F);
    }

    /**
     * 这一刀是普通斩还是 SA：当前连招状态是刀上那个 SA 的状态（或它的后续段）就算 SA
     */
    @Nonnull
    private static Component action(@Nonnull LivingEntity user, @Nonnull ItemStack blade, @Nullable Entity direct) {
        Object state = state(blade);
        if (state != null) {
            Object combo = Refl.call(state, "getComboSeq");
            Object sa = Refl.call(state, "getSlashArts");
            if (combo instanceof ResourceLocation c && sa != null) {
                for (String m : new String[]{"getComboState", "getComboStateJust"}) {
                    if (Refl.call(sa, m, user) instanceof ResourceLocation s
                            && (c.equals(s) || (c.getNamespace().equals(s.getNamespace()) && c.getPath().startsWith(s.getPath())))
                            && Refl.call(sa, "getDescription") instanceof Component desc) {
                        return ModTraces.tr("blade.sa", desc);
                    }
                }
            }
        }
        if (direct != null) {
            return TraceSources.entityName(direct);
        }
        return ModTraces.tr("blade.normal");
    }

    @Nonnull
    private static Component source(@Nullable LivingEntity attacker, @Nonnull ItemStack blade, @Nonnull Component action) {
        if (attacker == null || state(blade) == null) {
            return ModTraces.source(NS, action);
        }
        return ModTraces.source(NS, ModTraces.tr("blade.source", blade.getHoverName().copy(), action));
    }

    @Nullable
    @SuppressWarnings("unchecked")
    private static Object state(@Nonnull ItemStack blade) {
        if (blade.isEmpty() || !Refl.isA(blade.getItem(), ITEM)) {
            return null;
        }
        Object cap = Refl.getStatic(ITEM, "BLADESTATE");
        if (!(cap instanceof Capability<?> c)) {
            return null;
        }
        Optional<?> o = blade.getCapability((Capability<Object>) c).resolve();
        return o.orElse(null);
    }

    @Nonnull
    @SuppressWarnings("unchecked")
    private static Object rankName(@Nonnull LivingEntity e) {
        Object cap = Refl.getStatic(RANK_CAP, "RANK_POINT");
        if (cap instanceof Capability<?> c) {
            Object rp = e.getCapability((Capability<Object>) c).resolve().orElse(null);
            Object rank = Refl.call(rp, "getRank", e.level().getGameTime());
            if (rank instanceof Enum<?> en) {
                return en.name();
            }
        }
        return "?";
    }

    @Nonnull
    private static Component plain(@Nonnull Component c) {
        return c.copy().withStyle(s -> s.withColor((net.minecraft.network.chat.TextColor) null));
    }
}
