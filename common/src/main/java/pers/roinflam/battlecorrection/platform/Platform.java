package pers.roinflam.battlecorrection.platform;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** 加载器相关的查询和原版里只有加载器补丁才有的成员。实现由平台模块在 META-INF/services 里登记，经 {@link Services#platform()} 取。 */
public interface Platform {

    /** 物理客户端（含单人游戏的内置服务端线程）。 */
    boolean isClient();

    boolean isDevelopment();

    Path configDir();

    boolean isModLoaded(String modId);

    /** 模组列表里显示的名字；没装这个模组时为空。 */
    default Optional<String> modDisplayName(String modId) {
        return Optional.empty();
    }

    /** 跟着实体存盘的自定义数据。NeoForge 是 {@code getPersistentData()}，Fabric 由本模组自己存。 */
    CompoundTag persistentData(Entity entity);

    /** 物品自己声明的穿戴槽位；没有声明时返回 null，调用方按原版规则判。 */
    @Nullable
    EquipmentSlot equipmentSlotOf(ItemStack stack);

    /** 稀有度对应的名字样式。 */
    UnaryOperator<Style> rarityStyle(Rarity rarity);

    /** 物品能不能带这个附魔（附魔台和铁砧以外的判断，比如编辑器列出可选附魔）。 */
    boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment);

    /** 物品实际生效的属性修饰符（含加载器事件改过的结果）。 */
    ItemAttributeModifiers attributeModifiersOf(ItemStack stack);
}
