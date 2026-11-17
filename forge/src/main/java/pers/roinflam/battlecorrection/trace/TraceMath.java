package pers.roinflam.battlecorrection.trace;

import com.google.common.collect.Multimap;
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

    /**
     * 修饰符来自哪里：装备、药水效果；都对不上就用修饰符自己的名字
     */
    public record Source(@Nonnull Component who, @Nonnull Component what) {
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
                    map.putIfAbsent(m.getId(), new Source(itemOwner(stack), stack.getHoverName().copy()));
                }
            } catch (Throwable ignored) {
            }
        }
        for (MobEffectInstance inst : entity.getActiveEffects()) {
            MobEffect effect = inst.getEffect();
            AttributeModifier m = effect.getAttributeModifiers().get(attribute);
            if (m != null) {
                ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
                map.putIfAbsent(m.getId(), new Source(ModNames.ofId(id).name(),
                        Component.translatable("battlecorrection.trace.effect_level", effect.getDisplayName(), inst.getAmplifier() + 1)));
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
        steps.add(new TraceStep(TraceStep.Kind.ATTACKER, vanilla, baseLabel, 0F, (float) base, List.of()));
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
            steps.add(new TraceStep(TraceStep.Kind.VANILLA, vanilla,
                    Component.translatable("battlecorrection.trace.step.attribute_clamp"), (float) e, (float) sanitized, List.of()));
        }
        return steps;
    }

    @Nonnull
    private static TraceStep modifierStep(@Nonnull AttributeModifier m, @Nonnull Map<UUID, Source> sources,
                                          double before, double after, @Nonnull String op) {
        Source src = sources.get(m.getId());
        Component who;
        Component what;
        if (src != null) {
            who = src.who();
            what = Component.translatable("battlecorrection.trace.step.modifier", src.what(), op);
        } else {
            who = Component.translatable("battlecorrection.trace.who.modifier");
            what = Component.translatable("battlecorrection.trace.step.modifier", Component.literal(m.getName()), op);
        }
        List<Component> hover = List.of(
                Component.translatable("battlecorrection.trace.hover.modifier_name", m.getName()),
                Component.literal(m.getId().toString()));
        return new TraceStep(TraceStep.Kind.ATTACKER, who, what, (float) before, (float) after, hover);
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
