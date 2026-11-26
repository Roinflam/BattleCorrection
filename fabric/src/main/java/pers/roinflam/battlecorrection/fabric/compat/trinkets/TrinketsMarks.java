package pers.roinflam.battlecorrection.fabric.compat.trinkets;

import com.google.common.collect.Multimap;
import com.google.common.collect.Multimaps;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.SlotType;
import dev.emi.trinkets.api.Trinket;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.compat.CurioMark;
import pers.roinflam.battlecorrection.compat.slots.SlotAttributes;
import pers.roinflam.battlecorrection.config.ConfigAttribute;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 谓词、Trinkets mixin 和包装 Trinket 共用的判断和属性追加。 */
public final class TrinketsMarks {

    private TrinketsMarks() {
    }

    /** 1.20.1 的 SlotType 没有 getId，自己拼 {@code 组/槽} */
    public static String slotId(SlotType type) {
        return type.getGroup() + "/" + type.getName();
    }

    /** 带这个槽位（或 any）的标记、总开关开着。谓词每次悬停提示框都会对每一格调一遍，先读物品数据。 */
    public static boolean allows(ItemStack stack, SlotReference ref) {
        return CurioMark.canEquip(stack, slotId(ref.inventory().getSlotType()))
                && ConfigAttribute.CURIO_MARK_ENABLED.get();
    }

    /** 给 TrinketsApi#getTrinket 的返回值套上追加属性的包装 */
    public static Trinket wrap(Trinket trinket) {
        return AppendingTrinket.wrap(trinket);
    }

    /**
     * 在 Trinkets 算出的属性表后面追加本模组的属性，没有要加的就原样返回。
     * 返回新表而不是往原表里 put：别的模组的 Trinket 实现可能返回不可变表；Trinkets 之后还会对结果 removeAll，新表是可变的。
     * 新表和 Trinkets 默认实现一样用 ArrayList 存值，原表里 UUID 相同的几条不会被并掉。
     */
    public static Multimap<Attribute, AttributeModifier> appendModifiers(
            ItemStack stack, SlotReference ref, UUID slotUuid, Multimap<Attribute, AttributeModifier> original) {
        if (stack.isEmpty()) {
            return original;
        }
        List<Map.Entry<Attribute, AttributeModifier>> added = new ArrayList<>();
        SlotAttributes.collect(stack, slotId(ref.inventory().getSlotType()), false, slotUuid, original,
                (attribute, modifier) -> added.add(Map.entry(attribute, modifier)));
        if (added.isEmpty()) {
            return original;
        }
        Multimap<Attribute, AttributeModifier> result = Multimaps.newMultimap(new LinkedHashMap<>(), ArrayList::new);
        result.putAll(original);
        for (Map.Entry<Attribute, AttributeModifier> entry : added) {
            result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }
}
