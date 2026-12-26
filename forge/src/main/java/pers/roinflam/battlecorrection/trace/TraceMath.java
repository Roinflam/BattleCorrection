package pers.roinflam.battlecorrection.trace;

import com.google.common.collect.Multimap;
import net.minecraftforge.fml.ModList;
import pers.roinflam.battlecorrection.forge.compat.CurioMarkEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 原版公式的复算和属性修饰符的来源拆解
 */
public final class TraceMath {

    private TraceMath() {
    }

    public static boolean close(float a, float b) {
        if (a == b) {
            return true;
        }
        float diff = Math.abs(a - b);
        return diff <= 1.0E-4F * Math.max(1F, Math.max(Math.abs(a), Math.abs(b)));
    }

    @Nonnull
    public static String fmt(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return String.valueOf(v);
        }
        if (Math.abs(v) >= 1.0E6) {
            return String.format(Locale.ROOT, "%.3g", v);
        }
        String s = String.format(Locale.ROOT, "%.2f", v);
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "");
            if (s.endsWith(".")) {
                s = s.substring(0, s.length() - 1);
            }
        }
        return s.equals("-0") ? "0" : s;
    }

    @Nonnull
    public static String signed(double v) {
        return (v >= 0 ? "+" : "") + fmt(v);
    }

    @Nonnull
    public static Component times(float ratio) {
        return Component.translatable("battlecorrection.trace.op.times", fmt(ratio));
    }

    /**
     * 减伤类的说明：挡掉百分之几
     */
    @Nonnull
    public static Component blocked(float in, float out) {
        if (in <= 0F) {
            return Component.translatable("battlecorrection.trace.op.add", signed(out - in));
        }
        return Component.translatable("battlecorrection.trace.op.blocked", fmt(Math.round((1F - out / in) * 1000F) / 10F));
    }

    /**
     * 不知道别人是加还是乘时的说明：差额是整数就当加法，否则倍率是两位小数以内的就当乘法
     */
    @Nonnull
    public static Component change(float before, float after) {
        float d = after - before;
        if (before != 0F && after != 0F && Math.signum(before) == Math.signum(after) && Math.abs(d - Math.round(d)) > 0.005F) {
            float ratio = after / before;
            if (Math.abs(ratio * 100F - Math.round(ratio * 100F)) < 0.01F) {
                return times(ratio);
            }
        }
        return Component.translatable("battlecorrection.trace.op.add", signed(d));
    }

    /**
     * 「抗性提升 I」这样的效果名加等级
     */
    @Nonnull
    public static Component effectName(@Nonnull MobEffectInstance inst) {
        return Component.translatable("battlecorrection.trace.effect_level", inst.getEffect().getDisplayName(),
                Component.translatable("enchantment.level." + (inst.getAmplifier() + 1)));
    }

    /**
     * 武器附魔的加成：只有一个附魔起作用时主语就是它（锋利 V），几个时写武器名
     */
    @Nonnull
    public static TraceStep enchantStep(@Nonnull ItemStack weapon, @Nonnull MobType type, float before, float after,
                                        @Nonnull List<Component> hover) {
        Enchantment only = null;
        int level = 0;
        int count = 0;
        for (Map.Entry<Enchantment, Integer> e : EnchantmentHelper.getEnchantments(weapon).entrySet()) {
            if (e.getKey().getDamageBonus(e.getValue(), type, weapon) != 0F) {
                only = e.getKey();
                level = e.getValue();
                count++;
            }
        }
        Component who = count == 1 ? only.getFullname(level).copy().withStyle(s -> s.withColor((net.minecraft.network.chat.TextColor) null))
                : Component.translatable("battlecorrection.trace.subj.enchant", weapon.getHoverName());
        TraceStep st = new TraceStep(TraceStep.Kind.ATTACKER, who,
                Component.translatable("battlecorrection.trace.op.add", signed(after - before)), before, after, hover);
        if (count == 1) {
            ModNames.Owner owner = ModNames.ofId(BuiltInRegistries.ENCHANTMENT.getKey(only));
            if (!owner.vanilla()) {
                st = st.withMod(owner.name());
            }
        }
        return st;
    }

    /**
     * 修饰符来自哪里：装备、药水效果；都对不上就用修饰符自己的名字
     */
    public record Source(@Nonnull Component who, @Nonnull Component what, boolean vanilla, boolean item) {
    }

    @Nonnull
    public static Map<UUID, Source> modifierSources(@Nonnull LivingEntity entity, @Nonnull Attribute attribute) {
        Map<UUID, Source> map = new HashMap<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            try {
                Multimap<Attribute, AttributeModifier> mods = stack.getAttributeModifiers(slot);
                for (AttributeModifier m : mods.get(attribute)) {
                    ModNames.Owner owner = ModNames.ofId(BuiltInRegistries.ITEM.getKey(stack.getItem()));
                    map.putIfAbsent(m.getId(), new Source(owner.name(), stack.getHoverName().copy(), owner.vanilla(), true));
                }
            } catch (Throwable ignored) {
            }
        }
        if (ModList.get().isLoaded("curios")) {
            try {
                CurioMarkEvents.forEachModifier(entity, (stack, attr, m) -> {
                    if (attr == attribute) {
                        ModNames.Owner owner = ModNames.ofId(BuiltInRegistries.ITEM.getKey(stack.getItem()));
                        map.putIfAbsent(m.getId(), new Source(owner.name(), stack.getHoverName().copy(), owner.vanilla(), true));
                    }
                });
            } catch (Throwable ignored) {
            }
        }
        for (MobEffectInstance inst : entity.getActiveEffects()) {
            MobEffect effect = inst.getEffect();
            AttributeModifier m = effect.getAttributeModifiers().get(attribute);
            if (m != null) {
                ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
                map.putIfAbsent(m.getId(), new Source(ModNames.ofId(id).name(), effectName(inst), ModNames.ofId(id).vanilla(), false));
            }
        }
        return map;
    }

    @Nonnull
    public static Component itemOwner(@Nonnull ItemStack stack) {
        return ModNames.ofId(BuiltInRegistries.ITEM.getKey(stack.getItem())).name();
    }

    /**
     * 把属性值拆成「基础值 + 每条修饰符」的流水行，按原版 AttributeInstance 的顺序算
     *
     * @return 拆出的行；最后一行之后的值就是属性最终值（夹在属性范围内）
     */
    @Nonnull
    public static List<TraceStep> attributeSteps(@Nonnull LivingEntity entity, @Nonnull Attribute attribute,
                                                 @Nonnull Component baseLabel) {
        List<TraceStep> steps = new ArrayList<>();
        AttributeInstance inst = entity.getAttribute(attribute);
        Component vanilla = Component.translatable("battlecorrection.trace.who.vanilla");
        if (inst == null) {
            return steps;
        }
        Map<UUID, Source> sources = modifierSources(entity, attribute);
        double base = inst.getBaseValue();
        steps.add(new TraceStep(TraceStep.Kind.ATTACKER, baseLabel,
                Component.translatable("battlecorrection.trace.step.base_attack", fmt(base)), 0F, (float) base, List.of()));
        double d = base;
        for (AttributeModifier m : inst.getModifiers(AttributeModifier.Operation.ADDITION)) {
            double before = d;
            d += m.getAmount();
            steps.add(modifierStep(m, sources, before, d, signed(m.getAmount())));
        }
        double e = d;
        for (AttributeModifier m : inst.getModifiers(AttributeModifier.Operation.MULTIPLY_BASE)) {
            double before = e;
            e += d * m.getAmount();
            steps.add(modifierStep(m, sources, before, e, signed(m.getAmount() * 100) + "%"));
        }
        for (AttributeModifier m : inst.getModifiers(AttributeModifier.Operation.MULTIPLY_TOTAL)) {
            double before = e;
            e *= 1.0 + m.getAmount();
            steps.add(modifierStep(m, sources, before, e, "×" + fmt(1.0 + m.getAmount())));
        }
        double sanitized = attribute.sanitizeValue(e);
        if (sanitized != e) {
            steps.add(new TraceStep(TraceStep.Kind.VANILLA, Component.translatable("battlecorrection.trace.subj.attribute_clamp"),
                    Component.translatable("battlecorrection.trace.step.attribute_clamp"), (float) e, (float) sanitized, List.of()));
        }
        return steps;
    }

    @Nonnull
    private static TraceStep modifierStep(@Nonnull AttributeModifier m, @Nonnull Map<UUID, Source> sources,
                                          double before, double after, @Nonnull String op) {
        Source src = sources.get(m.getId());
        Component who = src == null ? Component.literal(m.getName())
                : src.item() ? Component.translatable("battlecorrection.trace.subj.item_attack", src.what()) : src.what();
        Component what = Component.translatable("battlecorrection.trace.step.modifier", op);
        List<Component> hover = List.of(
                Component.translatable("battlecorrection.trace.hover.modifier_name", m.getName()),
                Component.literal(m.getId().toString()));
        TraceStep st = new TraceStep(TraceStep.Kind.ATTACKER, who, what, (float) before, (float) after, hover);
        if (src == null) {
            return st.withMod(Component.translatable("battlecorrection.trace.who.modifier"));
        }
        return src.vanilla() ? st : st.withMod(src.who());
    }

    /**
     * 武器上每个附魔给的伤害加成（锋利、亡灵杀手……）
     */
    @Nonnull
    public static List<Component> enchantBonusLines(@Nonnull ItemStack weapon, @Nonnull MobType type) {
        List<Component> lines = new ArrayList<>();
        for (Map.Entry<Enchantment, Integer> e : EnchantmentHelper.getEnchantments(weapon).entrySet()) {
            float bonus = e.getKey().getDamageBonus(e.getValue(), type, weapon);
            if (bonus != 0F) {
                lines.add(Component.translatable("battlecorrection.trace.hover.enchant_line",
                        e.getKey().getFullname(e.getValue()), signed(bonus),
                        ModNames.ofId(BuiltInRegistries.ENCHANTMENT.getKey(e.getKey())).name()));
            }
        }
        return lines;
    }

    /**
     * 每件盔甲上的保护类附魔各给了多少点
     */
    @Nonnull
    public static List<Component> protectionLines(@Nonnull LivingEntity entity, @Nonnull DamageSource source) {
        List<Component> lines = new ArrayList<>();
        for (ItemStack stack : entity.getArmorSlots()) {
            if (stack.isEmpty()) {
                continue;
            }
            for (Map.Entry<Enchantment, Integer> e : EnchantmentHelper.getEnchantments(stack).entrySet()) {
                int points = e.getKey().getDamageProtection(e.getValue(), source);
                if (points != 0) {
                    lines.add(Component.translatable("battlecorrection.trace.hover.protection_line",
                            stack.getHoverName(), e.getKey().getFullname(e.getValue()), points));
                }
            }
        }
        return lines;
    }

    /**
     * 护甲 / 韧性的修饰符清单（悬停提示里用）
     */
    @Nonnull
    public static List<Component> attributeLines(@Nonnull LivingEntity entity, @Nonnull Attribute attribute,
                                                  @Nonnull Component title) {
        List<Component> lines = new ArrayList<>();
        AttributeInstance inst = entity.getAttribute(attribute);
        if (inst == null) {
            return lines;
        }
        lines.add(Component.translatable("battlecorrection.trace.hover.attr_title", title,
                fmt(inst.getValue()), fmt(inst.getBaseValue())));
        Map<UUID, Source> sources = modifierSources(entity, attribute);
        for (AttributeModifier m : inst.getModifiers()) {
            Source src = sources.get(m.getId());
            String op = switch (m.getOperation()) {
                case ADDITION -> signed(m.getAmount());
                case MULTIPLY_BASE -> signed(m.getAmount() * 100) + "%";
                case MULTIPLY_TOTAL -> "×" + fmt(1.0 + m.getAmount());
            };
            Component name = src != null ? src.what() : Component.literal(m.getName());
            Component who = src != null ? src.who() : Component.translatable("battlecorrection.trace.who.modifier");
            lines.add(Component.translatable("battlecorrection.trace.hover.attr_line", name, op, who));
        }
        return lines;
    }

}
