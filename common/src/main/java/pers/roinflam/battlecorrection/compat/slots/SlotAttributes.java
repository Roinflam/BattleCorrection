package pers.roinflam.battlecorrection.compat.slots;

import com.google.common.collect.Multimap;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.compat.CurioMark;
import pers.roinflam.battlecorrection.config.ConfigAttribute;
import pers.roinflam.battlecorrection.utils.Reference;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * 饰品栏里一件物品要追加的属性：命令写上去的附加属性 + 物品自身的属性。两个饰品栏后端在库算属性的那一处调用。
 * <p>
 * 这里不看总开关：属性始终跟着物品数据走。库摘下饰品时会重新算一遍属性表去移除，
 * 如果戴上和摘下之间开关被切了，算出来的两份对不上，就会留下摘不掉的残留属性。
 * 同理，物品自身属性只看"有没有标记"，不看开关。
 */
public final class SlotAttributes {

    private SlotAttributes() {
    }

    public static int collect(@Nonnull ItemStack stack, @Nonnull String slotId, boolean cosmetic,
                              @Nonnull ResourceLocation slotKey,
                              @Nonnull Multimap<Holder<Attribute>, AttributeModifier> original,
                              @Nonnull BiConsumer<Holder<Attribute>, AttributeModifier> sink) {
        if (cosmetic) {
            return 0;
        }
        boolean hasCustom = CurioMark.hasModifiers(stack);
        // 标记物品自身属性一律追加；普通饰品按配置
        ConfigAttribute.CurioNbtAttributes mode = CurioMark.isMarked(stack)
                ? ConfigAttribute.CurioNbtAttributes.ALL
                : ConfigAttribute.CURIO_NBT_ATTRIBUTES.get();
        if (!hasCustom && mode == ConfigAttribute.CurioNbtAttributes.OFF) {
            return 0;
        }

        int applied = 0;
        if (hasCustom) {
            applied += appendCustomModifiers(stack, slotId, sink);
        }
        if (mode != ConfigAttribute.CurioNbtAttributes.OFF) {
            applied += appendItemModifiers(stack, mode == ConfigAttribute.CurioNbtAttributes.MOD_ONLY, original, sink);
        }
        return applied;
    }

    private static int appendCustomModifiers(@Nonnull ItemStack stack, @Nonnull String slotId,
                                             @Nonnull BiConsumer<Holder<Attribute>, AttributeModifier> sink) {
        int applied = 0;
        for (CurioMark.ModifierEntry entry : CurioMark.getModifiers(stack)) {
            if (!entry.appliesTo(slotId)) {
                continue;
            }
            sink.accept(entry.attribute(), forSlot(entry.attribute(), entry.modifier()));
            applied++;
        }
        return applied;
    }

    // 只和库的原始列表比。命令附加的加成可以和物品原有的属性并存。
    private static int appendItemModifiers(@Nonnull ItemStack stack, boolean modOnly,
                                           @Nonnull Multimap<Holder<Attribute>, AttributeModifier> original,
                                           @Nonnull BiConsumer<Holder<Attribute>, AttributeModifier> sink) {
        int applied = 0;
        for (CurioMark.ItemModifier item : CurioMark.collectItemModifiers(stack)) {
            Holder<Attribute> attribute = item.attribute();
            if (modOnly && !isModAttribute(attribute)) {
                continue;
            }
            if (isDuplicate(original, attribute, item.modifier())) {
                continue;
            }
            sink.accept(attribute, forSlot(attribute, item.modifier()));
            applied++;
        }
        return applied;
    }

    private static boolean isModAttribute(@Nonnull Holder<Attribute> attribute) {
        return attribute.unwrapKey().map(key -> Reference.MOD_ID.equals(key.location().getNamespace())).orElse(false);
    }

    private static boolean isDuplicate(@Nonnull Multimap<Holder<Attribute>, AttributeModifier> modifiers,
                                       @Nonnull Holder<Attribute> attribute, @Nonnull AttributeModifier modifier) {
        for (AttributeModifier existing : modifiers.get(attribute)) {
            if (existing.operation() == modifier.operation()
                    && Double.compare(existing.amount(), modifier.amount()) == 0) {
                return true;
            }
        }
        return false;
    }

    private static List<? extends String> capSource;
    private static Map<ResourceLocation, Double> caps = Map.of();

    private static synchronized Map<ResourceLocation, Double> capTable() {
        List<? extends String> raw = ConfigAttribute.CURIO_ATTRIBUTE_CAPS.get();
        if (raw != capSource) {
            Map<ResourceLocation, Double> parsed = new HashMap<>();
            for (String line : raw) {
                int eq = line.lastIndexOf('=');
                if (eq <= 0) {
                    continue;
                }
                ResourceLocation id = ResourceLocation.tryParse(line.substring(0, eq).trim());
                if (id == null) {
                    continue;
                }
                try {
                    double cap = Double.parseDouble(line.substring(eq + 1).trim());
                    if (cap >= 0 && Double.isFinite(cap)) {
                        parsed.put(id, cap);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            caps = parsed;
            capSource = raw;
        }
        return caps;
    }

    private static AttributeModifier forSlot(Holder<Attribute> attribute, AttributeModifier original) {
        double amount = original.amount();
        if (amount > 0 && original.operation() == AttributeModifier.Operation.ADD_VALUE) {
            var key = attribute.unwrapKey();
            if (key.isPresent()) {
                amount = Math.min(amount, capTable().getOrDefault(key.get().location(), amount));
            }
        }
        return new AttributeModifier(slotId(original), amount, original.operation());
    }

    // 保留旧版联动调用的签名，修饰符 ID 不再随格子变化。
    @Nonnull
    public static AttributeModifier forSlot(@Nonnull ResourceLocation slotKey, @Nonnull AttributeModifier original) {
        return new AttributeModifier(slotId(original), original.amount(), original.operation());
    }

    private static ResourceLocation slotId(AttributeModifier original) {
        ResourceLocation id = original.id();
        return ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "slot/" + id.getNamespace() + "/" + id.getPath());
    }
}
