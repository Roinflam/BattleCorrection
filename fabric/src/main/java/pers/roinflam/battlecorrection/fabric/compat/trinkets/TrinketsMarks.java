package pers.roinflam.battlecorrection.fabric.compat.trinkets;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import dev.emi.trinkets.api.SlotReference;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.compat.CurioMark;
import pers.roinflam.battlecorrection.compat.slots.SlotAttributes;
import pers.roinflam.battlecorrection.config.ConfigAttribute;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 谓词、两个 Trinkets mixin 共用的判断和属性追加。 */
public final class TrinketsMarks {

    private TrinketsMarks() {
    }

    /** 带这个槽位（或 any）的标记、总开关开着。谓词每次悬停提示框都会对每一格调一遍，先读物品数据。 */
    public static boolean allows(ItemStack stack, SlotReference ref) {
        return CurioMark.canEquip(stack, ref.inventory().getSlotType().getId())
                && ConfigAttribute.CURIO_MARK_ENABLED.get();
    }

    /**
     * 在 Trinkets 算出的属性表后面追加本模组的属性，没有要加的就原样返回。
     * 返回新表而不是往原表里 put：别的模组的 Trinket 实现可能返回不可变表；Trinkets 之后还会对结果 removeAll，新表是可变的。
     */
    public static Multimap<Holder<Attribute>, AttributeModifier> appendModifiers(
            ItemStack stack, SlotReference ref, Multimap<Holder<Attribute>, AttributeModifier> original) {
        if (stack.isEmpty()) {
            return original;
        }
        List<Map.Entry<Holder<Attribute>, AttributeModifier>> added = new ArrayList<>();
        SlotAttributes.collect(stack, ref.inventory().getSlotType().getId(), false,
                dev.emi.trinkets.api.SlotAttributes.getIdentifier(ref), original,
                (attribute, modifier) -> added.add(Map.entry(attribute, modifier)));
        if (added.isEmpty()) {
            return original;
        }
        Multimap<Holder<Attribute>, AttributeModifier> result = LinkedHashMultimap.create(original);
        for (Map.Entry<Holder<Attribute>, AttributeModifier> entry : added) {
            result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }
}
