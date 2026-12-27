package pers.roinflam.battlecorrection.utils.util;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import pers.roinflam.battlecorrection.compat.BaubleMark;
import pers.roinflam.battlecorrection.compat.BaublesIntegration;
import pers.roinflam.battlecorrection.utils.LogUtil;
import pers.roinflam.battlecorrection.utils.ReflectionCache;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 属性工具类
 * 提供属性值计算和修改器管理功能（支持Baubles饰品栏）
 */
public class AttributesUtil {

    /**
     * 获取实体的属性值（包含装备加成，含饰品栏）
     */
    public static float getAttributeValue(@Nonnull EntityLivingBase entityLivingBase,
                                          @Nonnull IAttribute attribute) {
        return getAttributeValue(entityLivingBase, attribute, 0);
    }

    /**
     * 获取实体的属性值（包含装备加成和额外值，含饰品栏）
     * 装备和饰品按物品现算，其他模组直接加在实体身上的修饰从属性实例补上
     */
    public static float getAttributeValue(@Nonnull EntityLivingBase entityLivingBase,
                                          @Nonnull IAttribute attribute,
                                          double value) {
        IAttributeInstance instance = entityLivingBase.getEntityAttribute(attribute);
        double base = (instance != null ? instance.getBaseValue() : attribute.getDefaultValue()) + value;

        // 属性实例每 tick 才同步一次装备，换武器的当下还是旧的，所以装备以物品为准
        Set<UUID> equipmentIds = new HashSet<>();
        List<Double>[] modifiers = collectModifiersFromEquipment(entityLivingBase, attribute, equipmentIds);
        if (instance != null) {
            collectFromInstance(entityLivingBase, instance, attribute, equipmentIds, modifiers);
        }

        float finalValue = (float) calculateFinalValue(base, modifiers[0], modifiers[1], modifiers[2]);

        // 调试日志
        if (LogUtil.isDetailed() && modifiers[0].size() + modifiers[1].size() + modifiers[2].size() > 0) {
            LogUtil.debug(String.format("属性计算 [%s] 实体=%s: 基础=%.2f, 加法=%d个, 乘法1=%d个, 乘法2=%d个, 最终=%.2f",
                    attribute.getName(), entityLivingBase.getName(), base,
                    modifiers[0].size(), modifiers[1].size(), modifiers[2].size(), finalValue));
        }

        return finalValue;
    }

    /**
     * 从装备中收集属性修改器（包括饰品栏）
     * 返回三个列表：[0]=加法修改器, [1]=乘法修改器1, [2]=乘法修改器2
     */
    @Nonnull
    private static List<Double>[] collectModifiersFromEquipment(@Nonnull EntityLivingBase entity,
                                                                @Nonnull IAttribute attribute,
                                                                @Nonnull Set<UUID> ids) {
        @SuppressWarnings("unchecked")
        List<Double>[] result = new List[3];
        result[0] = new ArrayList<>(); // 加法修改器（operation 0）
        result[1] = new ArrayList<>(); // 乘法修改器1（operation 1）
        result[2] = new ArrayList<>(); // 乘法修改器2（operation 2）

        // 主手和副手
        collectFromSlot(entity.getHeldItemMainhand(), EntityEquipmentSlot.MAINHAND, attribute, result, ids);
        collectFromSlot(entity.getHeldItemOffhand(), EntityEquipmentSlot.OFFHAND, attribute, result, ids);

        // 盔甲槽
        EntityEquipmentSlot[] armorSlots = {
                EntityEquipmentSlot.FEET,
                EntityEquipmentSlot.LEGS,
                EntityEquipmentSlot.CHEST,
                EntityEquipmentSlot.HEAD
        };

        int index = 0;
        for (@Nonnull ItemStack armorPiece : entity.getArmorInventoryList()) {
            if (index < armorSlots.length) {
                collectFromSlot(armorPiece, armorSlots[index], attribute, result, ids);
                index++;
            }
        }

        // 饰品栏（没装 Baubles 或不是玩家时返回空列表）
        List<Double>[] baublesModifiers = BaublesIntegration.collectModifiers(entity, attribute);
        result[0].addAll(baublesModifiers[0]);
        result[1].addAll(baublesModifiers[1]);
        result[2].addAll(baublesModifiers[2]);

        return result;
    }

    /**
     * 从单个装备槽收集属性修改器
     */
    private static void collectFromSlot(@Nonnull ItemStack itemStack,
                                        @Nonnull EntityEquipmentSlot slot,
                                        @Nonnull IAttribute attribute,
                                        @Nonnull List<Double>[] result,
                                        @Nonnull Set<UUID> ids) {
        if (!itemStack.isEmpty()) {
            // 标记成"只当饰品用"的物品拿在手上、穿在身上都不生效，只在饰品栏里算；
            // UUID 照记，原版加到实例上还没撤掉的那份也不能算
            boolean baubleOnly = BaubleMark.isBaubleOnly(itemStack);
            Multimap<String, AttributeModifier> modifiers = itemStack.getAttributeModifiers(slot);
            for (@Nonnull AttributeModifier modifier : modifiers.get(attribute.getName())) {
                ids.add(modifier.getID());
                if (baubleOnly) {
                    continue;
                }
                int operation = modifier.getOperation();
                if (operation >= 0 && operation <= 2) {
                    result[operation].add(modifier.getAmount());
                    if (LogUtil.isDetailed()) {
                        LogUtil.debug(String.format("  从装备槽 %s 获取属性: %s = %.2f (运算:%d)",
                                slot.getName(), attribute.getName(), modifier.getAmount(), operation));
                    }
                }
            }
        }
    }

    /**
     * 补上属性实例里不是来自装备和饰品的修饰
     */
    private static void collectFromInstance(@Nonnull EntityLivingBase entity,
                                            @Nonnull IAttributeInstance instance,
                                            @Nonnull IAttribute attribute,
                                            @Nonnull Set<UUID> equipmentIds,
                                            @Nonnull List<Double>[] result) {
        boolean oldEquipmentAdded = false;
        for (int operation = 0; operation <= 2; operation++) {
            for (AttributeModifier modifier : instance.getModifiersByOperation(operation)) {
                UUID id = modifier.getID();
                if (equipmentIds.contains(id) || BaublesIntegration.isBaubleModifier(entity, attribute.getName(), id)) {
                    continue;
                }
                if (!oldEquipmentAdded) {
                    oldEquipmentAdded = true;
                    addOldEquipmentIds(entity, attribute, equipmentIds);
                    if (equipmentIds.contains(id)) {
                        continue;
                    }
                }
                result[operation].add(modifier.getAmount());
                if (LogUtil.isDetailed()) {
                    LogUtil.debug(String.format("  从实体属性获取: %s = %.2f (运算:%d, 来源:%s)",
                            attribute.getName(), modifier.getAmount(), operation, modifier.getName()));
                }
            }
        }
    }

    /**
     * 刚换下来、原版下一 tick 才会从实例上撤掉的装备修饰，不排除的话切武器瞬间能吃到两把的加成
     */
    private static void addOldEquipmentIds(@Nonnull EntityLivingBase entity,
                                           @Nonnull IAttribute attribute,
                                           @Nonnull Set<UUID> ids) {
        for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
            ItemStack applied = ReflectionCache.getAppliedEquipment(entity, slot);
            if (!applied.isEmpty()) {
                for (AttributeModifier modifier : applied.getAttributeModifiers(slot).get(attribute.getName())) {
                    ids.add(modifier.getID());
                }
            }
        }
    }

    /**
     * 计算最终属性值
     * 根据 Minecraft 的属性计算规则：先加法，再乘法1，最后乘法2
     */
    private static double calculateFinalValue(double base,
                                              @Nonnull List<Double> additive,
                                              @Nonnull List<Double> multiplicative1,
                                              @Nonnull List<Double> multiplicative2) {
        // 加法修改器
        for (double amount : additive) {
            base += amount;
        }

        // 乘法修改器1（基于原始基础值）
        double result = base;
        for (double amount : multiplicative1) {
            result += base * amount;
        }

        // 乘法修改器2（基于当前值）
        for (double amount : multiplicative2) {
            result *= (1.0D + amount);
        }

        return result;
    }

    /**
     * 获取物品上的自定义属性修改器（从NBT直接读取）
     */
    @Nonnull
    public static Multimap<String, AttributeModifier> getAnyAttributeModifiers(@Nonnull ItemStack itemStack) {
        Multimap<String, AttributeModifier> multimap = HashMultimap.create();
        NBTTagCompound nbtTagCompound = itemStack.getTagCompound();

        if (itemStack.hasTagCompound() && nbtTagCompound.hasKey("AttributeModifiers", 9)) {
            NBTTagList nbttaglist = nbtTagCompound.getTagList("AttributeModifiers", 10);
            for (int i = nbttaglist.tagCount() - 1; i >= 0; --i) {
                NBTTagCompound nbttagcompound = nbttaglist.getCompoundTagAt(i);
                AttributeModifier attributemodifier = SharedMonsterAttributes.readAttributeModifierFromNBT(nbttagcompound);
                multimap.put(nbttagcompound.getString("AttributeName"), attributemodifier);
            }
        }

        return multimap;
    }
}