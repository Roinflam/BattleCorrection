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

    /**
     * 算出要追加的属性，逐条交给 {@code sink}
     *
     * @param stack    物品
     * @param slotId   饰品栏类型 id
     * @param cosmetic 是不是装饰栏（装饰栏只管外观，不给属性）
     * @param slotUuid 这一格的 UUID，用来派生每格专用的修饰符 UUID
     * @param original 库自己已经算出的属性表，物品自身属性和它重复的不再追加
     * @param sink     接收追加的属性
     * @return 追加的条数
     */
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
        // a) 命令写上去的附加属性
        if (hasCustom) {
            applied += appendCustomModifiers(stack, slotId, slotUuid, sink);
        }
        // b) 物品自身的属性
        if (mode != ConfigAttribute.CurioNbtAttributes.OFF) {
            applied += appendItemModifiers(stack, slotUuid, mode == ConfigAttribute.CurioNbtAttributes.MOD_ONLY, original, sink);
        }
        return applied;
    }

    private static int appendCustomModifiers(@Nonnull ItemStack stack, @Nonnull String slotId, @Nonnull UUID slotUuid,
                                             @Nonnull BiConsumer<Attribute, AttributeModifier> sink) {
        int applied = 0;
        for (CurioMark.ModifierEntry entry : CurioMark.getModifiers(stack)) {
            if (!entry.appliesTo(slotId)) {
                continue;
            }
            sink.accept(entry.attribute(), forSlot(slotUuid, entry.modifier()));
            applied++;
        }
        return applied;
    }

    /**
     * 追加物品自身的属性（原版格式）
     * <p>
     * 收集逻辑见 {@link CurioMark#collectItemModifiers(ItemStack)}，这里负责按范围过滤，再换成"属于这个格子"的 UUID 追加。
     * <p>
     * 去重：库自己算出来的属性表里已经有同属性、同运算方式、同数值的一条，就跳过。有些饰品模组会把同一份属性既写进
     * 库的接口又写进原版路径，不去重就翻倍；只和库的原表比，不和本模组命令追加的那批比，
     * 命令追加的属性本来就是要叠上去的。
     */
    private static int appendItemModifiers(@Nonnull ItemStack stack, @Nonnull UUID slotUuid, boolean modOnly,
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
            sink.accept(attribute, forSlot(slotUuid, item.modifier()));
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

    /**
     * 把修饰符改成"属于这个格子"的版本
     * <p>
     * 把格子的 UUID 混进修饰符 UUID：同一格子每次算出来都一样（摘下时才能精确移除），
     * 不同格子互不相同（两件一样的饰品戴在两个格子里会分别生效，不会互相覆盖）。
     * 对物品自身属性尤其重要：所有胸甲共用同一个护甲修饰符 UUID，不混的话，饰品栏里的胸甲会顶掉
     * 身上真正穿着的胸甲的护甲，摘下饰品时还会把它一起删掉。
     */
    @Nonnull
    public static AttributeModifier forSlot(@Nonnull UUID slotUuid, @Nonnull AttributeModifier original) {
        return new AttributeModifier(
                mixUuid(slotUuid, original.getId()),
                original.getName(),
                original.getAmount(),
                original.getOperation()
        );
    }

    /** 两个 UUID 按位异或，得到稳定且互不冲突的新 UUID */
    @Nonnull
    public static UUID mixUuid(@Nonnull UUID slotUuid, @Nonnull UUID modifierUuid) {
        return new UUID(slotUuid.getMostSignificantBits() ^ modifierUuid.getMostSignificantBits(),
                slotUuid.getLeastSignificantBits() ^ modifierUuid.getLeastSignificantBits());
    }
}
