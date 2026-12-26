package pers.roinflam.battlecorrection.compat.slots;

import com.google.common.collect.Multimap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.compat.CurioMark;
import pers.roinflam.battlecorrection.config.ConfigAttribute;
import pers.roinflam.battlecorrection.utils.Reference;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * 饰品栏里一件物品要追加的属性：命令写上去的附加属性 + 物品自身的属性。两个饰品栏后端在库算属性的那一处调用。
 * <p>
 * 这里不看总开关：属性始终跟着 NBT 走。库摘下饰品时会重新算一遍属性表去移除，
 * 如果戴上和摘下之间开关被切了，算出来的两份对不上，就会留下摘不掉的残留属性。
 * 同理，物品自身属性只看"有没有标记"，不看开关。
 */
public final class SlotAttributes {

    private SlotAttributes() {
    }

    public static int collect(@Nonnull ItemStack stack, @Nonnull String slotId, boolean cosmetic,
                              @Nonnull UUID slotUuid,
                              @Nonnull Multimap<Attribute, AttributeModifier> original,
                              @Nonnull BiConsumer<Attribute, AttributeModifier> sink) {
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
                                             @Nonnull BiConsumer<Attribute, AttributeModifier> sink) {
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
                                           @Nonnull Multimap<Attribute, AttributeModifier> original,
                                           @Nonnull BiConsumer<Attribute, AttributeModifier> sink) {
        int applied = 0;
        for (CurioMark.ItemModifier item : CurioMark.collectItemModifiers(stack)) {
            Attribute attribute = item.attribute();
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

    private static boolean isModAttribute(@Nonnull Attribute attribute) {
        @Nullable ResourceLocation key = BuiltInRegistries.ATTRIBUTE.getKey(attribute);
        return key != null && Reference.MOD_ID.equals(key.getNamespace());
    }

    private static boolean isDuplicate(@Nonnull Multimap<Attribute, AttributeModifier> modifiers,
                                       @Nonnull Attribute attribute, @Nonnull AttributeModifier modifier) {
        for (AttributeModifier existing : modifiers.get(attribute)) {
            if (existing.getOperation() == modifier.getOperation()
                    && Double.compare(existing.getAmount(), modifier.getAmount()) == 0) {
                return true;
            }
        }
        return false;
    }

    // 副本共用一条修饰，但不能和身上盔甲的原 UUID 冲突。
    private static final UUID SLOT_SALT = new UUID(0x6c3b1f4e9a2d4c57L, 0x8e1f0b7a3d5c9e21L);

    @Nonnull
    public static AttributeModifier forSlot(@Nonnull Attribute attribute,
                                            @Nonnull AttributeModifier original) {
        return new AttributeModifier(
                mixUuid(SLOT_SALT, original.getId()),
                original.getName(),
                capped(attribute, original),
                original.getOperation()
        );
    }

    /** 饰品栏修饰符 UUID 还原成物品上那条修饰的 UUID（异或两次还原） */
    @Nonnull
    public static UUID itemModifierId(@Nonnull UUID slotModifierId) {
        return mixUuid(SLOT_SALT, slotModifierId);
    }

    private static List<? extends String> capSource;
    private static Map<Attribute, Double> caps = Map.of();

    /**
     * 配置 curioAttributeCaps 里列了的属性，加法修饰单条截到上限；只压正值，百分比修饰不管。
     * 不改物品数据，摘下时按 UUID 移除，上限中途改了也删得掉。
     */
    private static double capped(@Nonnull Attribute attribute, @Nonnull AttributeModifier modifier) {
        double amount = modifier.getAmount();
        if (modifier.getOperation() != AttributeModifier.Operation.ADDITION || !(amount > 0)) {
            return amount;
        }
        Double cap = capTable().get(attribute);
        return cap != null && amount > cap ? cap : amount;
    }

    @Nonnull
    private static synchronized Map<Attribute, Double> capTable() {
        List<? extends String> raw = ConfigAttribute.CURIO_ATTRIBUTE_CAPS.get();
        if (raw != capSource) {
            Map<Attribute, Double> parsed = new HashMap<>();
            for (String line : raw) {
                int eq = line.lastIndexOf('=');
                if (eq <= 0) {
                    continue;
                }
                ResourceLocation id = ResourceLocation.tryParse(line.substring(0, eq).trim());
                Attribute attribute = id == null ? null : BuiltInRegistries.ATTRIBUTE.get(id);
                if (attribute == null) {
                    continue;
                }
                try {
                    double cap = Double.parseDouble(line.substring(eq + 1).trim());
                    if (cap >= 0 && Double.isFinite(cap)) {
                        parsed.put(attribute, cap);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            caps = parsed;
            capSource = raw;
        }
        return caps;
    }

    /** 两个 UUID 按位异或，得到稳定且互不冲突的新 UUID */
    @Nonnull
    public static UUID mixUuid(@Nonnull UUID slotUuid, @Nonnull UUID modifierUuid) {
        return new UUID(slotUuid.getMostSignificantBits() ^ modifierUuid.getMostSignificantBits(),
                slotUuid.getLeastSignificantBits() ^ modifierUuid.getLeastSignificantBits());
    }
}
