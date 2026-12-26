package pers.roinflam.battlecorrection.fabric.compat.trinkets;

import com.google.common.collect.Multimap;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.Trinket;
import dev.emi.trinkets.api.TrinketEnums;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.compat.slots.SlotAttributes;
import pers.roinflam.battlecorrection.compat.slots.SlotReapply;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Trinkets 3.7.2 没有统一取饰品属性的入口，戴上、摘下、读档清理、提示框和 trinkets:relevant 谓词各自调
 * {@code TrinketsApi.getTrinket(item).getModifiers(...)}。所以在 getTrinket 的返回处把结果换成这个包装，
 * getModifiers 在原结果后面追加本模组的属性，其余方法原样转发。
 * <p>
 * 摘下时 Trinkets 会重新算一遍再移除，追加的内容只能由物品和格子决定。
 * getTrinket 每刻对每一格都会调，包装按原 Trinket 缓存；按原对象而不是按物品缓存，别的模组晚注册的 Trinket 也能换上。
 */
final class AppendingTrinket implements Trinket {

    private static final Map<Trinket, AppendingTrinket> CACHE = new ConcurrentHashMap<>();

    private final Trinket delegate;

    private AppendingTrinket(Trinket delegate) {
        this.delegate = delegate;
    }

    static Trinket wrap(Trinket trinket) {
        if (trinket == null || trinket instanceof AppendingTrinket) {
            return trinket;
        }
        return CACHE.computeIfAbsent(trinket, AppendingTrinket::new);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getModifiers(ItemStack stack, SlotReference slot, LivingEntity entity, UUID uuid) {
        return TrinketsMarks.appendModifiers(stack, slot, uuid, delegate.getModifiers(stack, slot, entity, uuid));
    }

    @Override
    public void tick(ItemStack stack, SlotReference slot, LivingEntity entity) {
        delegate.tick(stack, slot, entity);
    }

    @Override
    public void onEquip(ItemStack stack, SlotReference slot, LivingEntity entity) {
        delegate.onEquip(stack, slot, entity);
    }

    @Override
    public void onUnequip(ItemStack stack, SlotReference slot, LivingEntity entity) {
        delegate.onUnequip(stack, slot, entity);
        SlotReapply.removed(entity, stack);
    }

    void restore(ItemStack stack, SlotReference ref, LivingEntity entity) {
        UUID uuid = dev.emi.trinkets.api.SlotAttributes.getUuid(ref);
        var original = delegate.getModifiers(stack, ref, entity, uuid);
        SlotAttributes.collect(stack, TrinketsMarks.slotId(ref.inventory().getSlotType()), false, uuid, original,
                (attribute, modifier) -> {
                    var instance = entity.getAttribute(attribute);
                    if (instance != null && instance.getModifier(modifier.getId()) == null) {
                        instance.addTransientModifier(modifier);
                    }
                });
    }

    @Override
    public boolean canEquip(ItemStack stack, SlotReference slot, LivingEntity entity) {
        return delegate.canEquip(stack, slot, entity);
    }

    @Override
    public boolean canUnequip(ItemStack stack, SlotReference slot, LivingEntity entity) {
        return delegate.canUnequip(stack, slot, entity);
    }

    @Override
    public void onBreak(ItemStack stack, SlotReference slot, LivingEntity entity) {
        delegate.onBreak(stack, slot, entity);
    }

    @Override
    public TrinketEnums.DropRule getDropRule(ItemStack stack, SlotReference slot, LivingEntity entity) {
        return delegate.getDropRule(stack, slot, entity);
    }
}
