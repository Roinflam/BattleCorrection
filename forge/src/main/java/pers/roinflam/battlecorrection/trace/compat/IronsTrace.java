package pers.roinflam.battlecorrection.trace.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraftforge.registries.ForgeRegistries;
import pers.roinflam.battlecorrection.trace.CallerInfo;
import pers.roinflam.battlecorrection.trace.DamageTracer;
import pers.roinflam.battlecorrection.trace.TraceMath;
import pers.roinflam.battlecorrection.trace.TracePhase;
import pers.roinflam.battlecorrection.trace.TraceStep;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 铁魔法（Iron's Spells 'n Spellbooks 3.x）。法术威力 = (基础威力 + 每级成长 × (等级 − 1)) × 法术强度 × 学派强度 × 法术配置，
 * 多数法术直接拿它当伤害；DamageSources.applyDamage 发 SpellDamageEvent，再乘目标的法术抗性，最后调 hurt
 */
public final class IronsTrace {

    private static final String NS = "irons_spellbooks";
    private static final String SPELL_SOURCE = "io.redspace.ironsspellbooks.damage.SpellDamageSource";
    private static final String SOURCES = "io.redspace.ironsspellbooks.damage.DamageSources";

    /**
     * 施法者 + 法术 → 最近一次算出的威力。弹射物飞一会儿才命中，命中时已经拿不到施法等级，只能按施法时记下的对
     */
    private static final Map<String, Power> POWERS = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Power> eldest) {
            return size() > 256;
        }
    };

    private static final ThreadLocal<Pending> PENDING = new ThreadLocal<>();

    private record Power(int level, float value, float raw, float spellPower, float schoolPower, float config) {
    }

    private static final class Pending {
        final Entity target;
        final DamageSource src;
        final float base;
        @Nullable
        Object event;
        final List<Change> changes = new ArrayList<>();

        Pending(Entity target, DamageSource src, float base) {
            this.target = target;
            this.src = src;
            this.base = base;
        }
    }

    private record Change(CallerInfo.Caller caller, float before, float after) {
    }

    private IronsTrace() {
    }

    static void clear() {
        PENDING.remove();
    }

    /**
     * AbstractSpell.getSpellPower(level, entity) 的返回
     */
    public static void power(@Nonnull Object spell, int level, @Nullable Entity caster, float value) {
        if (!DamageTracer.active || !(caster instanceof LivingEntity living) || caster.level().isClientSide) {
            return;
        }
        float base = Refl.num(Refl.get(spell, "baseSpellPower"), Float.NaN);
        float per = Refl.num(Refl.get(spell, "spellPowerPerLevel"), Float.NaN);
        float raw = base + per * (level - 1);
        Attribute sp = ForgeRegistries.ATTRIBUTES.getValue(new ResourceLocation(NS, "spell_power"));
        float spellPower = sp != null && living.getAttribute(sp) != null ? (float) living.getAttributeValue(sp) : 1F;
        float school = Refl.num(Refl.call(Refl.call(spell, "getSchoolType"), "getPowerFor", living), 1F);
        float config = raw * spellPower * school != 0F ? value / (raw * spellPower * school) : 1F;
        synchronized (POWERS) {
            POWERS.put(key(caster, spell), new Power(level, value, raw, spellPower, school, config));
        }
    }

    public static void applyHead(@Nonnull Entity target, float base, @Nonnull DamageSource src) {
        if (!DamageTracer.active || target.level().isClientSide || !Refl.isA(src, SPELL_SOURCE)
                || !DamageTracer.wants(src.getEntity(), target)) {
            return;
        }
        PENDING.set(new Pending(target, src, base));
    }

    public static void eventCreated(@Nonnull Object ev) {
        Pending p = PENDING.get();
        if (p != null && Refl.call(ev, "getSpellDamageSource") == p.src) {
            p.event = ev;
        }
    }

    public static void eventSet(@Nonnull Object ev, float value) {
        Pending p = PENDING.get();
        if (p == null || p.event != ev) {
            return;
        }
        float before = Refl.num(Refl.call(ev, "getAmount"), Float.NaN);
        if (before != value) {
            p.changes.add(new Change(CallerInfo.find(), before, value));
        }
    }

    @Nullable
    static DamageTracer.Breakdown describe(@Nonnull DamageSource src, @Nonnull LivingEntity victim, float amount) {
        Pending p = PENDING.get();
        if (p == null || p.src != src || p.target != victim) {
            return null;
        }
        PENDING.remove();
        Object spell = Refl.call(src, "spell");
        if (spell == null) {
            return null;
        }
        Component name = Refl.call(spell, "getComponentId") instanceof String id ? Component.translatable(id) : Component.literal("?");
        Object school = Refl.call(spell, "getSchoolType");
        Component schoolName = Refl.call(school, "getDisplayName") instanceof Component c ? plain(c) : Component.literal("?");
        Entity caster = src.getEntity();
        Power power = null;
        if (caster != null) {
            synchronized (POWERS) {
                power = POWERS.get(key(caster, spell));
            }
        }
        List<TraceStep> steps = new ArrayList<>();
        float v;
        Component title;
        if (power != null && !Float.isNaN(power.raw())) {
            title = ModTraces.tr("spell.level", name, power.level());
            v = power.raw();
            steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SPELL, title, ModTraces.tr("spell.base", TraceMath.fmt(v)),
                    0F, v, List.of(ModTraces.tr("spell.base_hover", Refl.num(Refl.get(spell, "baseSpellPower"), 0F),
                            Refl.num(Refl.get(spell, "spellPowerPerLevel"), 0F))), NS));
            if (power.spellPower() != 1F) {
                Attribute sp = ForgeRegistries.ATTRIBUTES.getValue(new ResourceLocation(NS, "spell_power"));
                Component who = sp != null ? Component.translatable(sp.getDescriptionId()) : ModTraces.tr("spell.power_who");
                steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SPELL, who, TraceMath.times(power.spellPower()),
                        v, v * power.spellPower(), List.of(), NS));
                v *= power.spellPower();
            }
            if (power.schoolPower() != 1F) {
                steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SPELL, ModTraces.tr("spell.school_who", schoolName),
                        TraceMath.times(power.schoolPower()), v, v * power.schoolPower(), List.of(), NS));
                v *= power.schoolPower();
            }
            if (!TraceMath.close(power.config(), 1F)) {
                steps.add(ModTraces.row(TraceStep.Kind.MOD, TracePhase.SPELL, ModTraces.tr("spell.config_who"),
                        TraceMath.times(power.config()), v, power.value(), List.of(ModTraces.tr("spell.config_hover")), NS));
            }
            v = power.value();
            if (!TraceMath.close(v, p.base)) {
                // 有的法术在威力之外再加减（武器攻击力、目标血量比例……），法术内部算的，只能报合计
                steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SPELL, ModTraces.tr("spell.formula_who", name), TraceMath.change(v, p.base),
                        v, p.base, List.of(ModTraces.tr("spell.formula_hover")), NS));
                v = p.base;
            }
        } else {
            title = name;
            v = p.base;
            steps.add(ModTraces.row(TraceStep.Kind.ATTACKER, TracePhase.SPELL, name, ModTraces.tr("spell.damage", TraceMath.fmt(v)),
                    0F, v, List.of(ModTraces.tr("spell.no_level_hover")), NS));
        }
        for (Change c : p.changes) {
            Component who = c.caller().object() != null ? c.caller().object() : c.caller().owner().name();
            steps.add(ModTraces.row(TraceStep.Kind.MOD, TracePhase.SPELL, who, TraceMath.change(v, c.after()), v, c.after(),
                    List.of(Component.literal(c.caller().where()), ModTraces.tr("spell.event_hover")), null));
            v = c.after();
        }
        float evAmount = p.event != null ? Refl.num(Refl.call(p.event, "getAmount"), v) : v;
        if (!TraceMath.close(v, evAmount)) {
            steps.add(ModTraces.row(TraceStep.Kind.UNKNOWN, TracePhase.SPELL, Component.translatable("battlecorrection.trace.who.unknown"),
                    TraceMath.change(v, evAmount), v, evAmount, List.of(ModTraces.tr("spell.event_hover")), null));
            v = evAmount;
        }
        float resist = Refl.num(Refl.callStatic(SOURCES, "getResist", victim, school), 1F);
        if (!TraceMath.close(resist, 1F)) {
            steps.add(ModTraces.row(TraceStep.Kind.VANILLA, TracePhase.SPELL_RESIST, ModTraces.tr("spell.resist_who", schoolName),
                    TraceMath.times(resist), v, v * resist, resistHover(victim, school), NS));
            v *= resist;
        }
        return new DamageTracer.Breakdown(ModTraces.source(NS, title), null, v, steps);
    }

    @Nonnull
    private static List<Component> resistHover(@Nonnull LivingEntity victim, @Nullable Object school) {
        Attribute base = ForgeRegistries.ATTRIBUTES.getValue(new ResourceLocation(NS, "spell_resist"));
        float all = base != null && victim.getAttribute(base) != null ? (float) victim.getAttributeValue(base) : 1F;
        float sch = Refl.num(Refl.call(school, "getResistanceFor", victim), 1F);
        return List.of(ModTraces.tr("spell.resist_hover", TraceMath.fmt(all), TraceMath.fmt(sch)));
    }

    @Nonnull
    private static String key(@Nonnull Entity caster, @Nonnull Object spell) {
        return caster.getUUID() + "|" + Refl.call(spell, "getSpellId");
    }

    @Nonnull
    private static Component plain(@Nonnull Component c) {
        return c.copy().withStyle(s -> s.withColor((net.minecraft.network.chat.TextColor) null));
    }
}
