package pers.roinflam.battlecorrection.compat.slots;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 饰品栏库（Curios / Trinkets）的统一入口。common 里的编辑器、命令、提示框、包处理只认这个接口；
 * 实现在平台模块里，只在装了对应的库时才加载。
 * <p>
 * 槽位 id 用所在平台那个库的原生 id（Curios 是 {@code ring}，Trinkets 是 {@code hand/ring}）。
 * 穿戴、登录恢复这类要挂库自己事件的部分由各后端在平台模块里接，不经过这里。
 */
public interface SlotBackend {

    /** 单种饰品栏数量上限 */
    int MAX_SLOTS = 64;

    Pattern DEFAULT_ID_PATTERN = Pattern.compile("[a-z0-9_.\\-]{1,32}");

    /** 库装没装。会在背包点击、生物 AI、每帧提示框里被调，实现只能读字段。 */
    boolean present();

    /** 库里定义的全部槽位类型。 */
    Collection<String> slotIds(boolean client);

    /** 数据包分配给玩家的槽位类型。 */
    Collection<String> playerSlotIds(boolean client);

    /** 槽位显示名的翻译键。 */
    String slotNameKey(String slotId);

    /** 库自己认为这件物品能进哪些槽（不算本模组的标记）。 */
    Set<String> validSlots(ItemStack stack, boolean client);

    /** 玩家有没有饰品栏（一种槽都没分配到的玩家没有）。 */
    boolean hasInventory(Player player);

    /** 玩家当前有的每种槽位和格子数，按 id 排序；没有饰品栏时为空表。 */
    Map<String, Integer> slotCounts(Player player);

    /** 编辑器、命令里输入的槽位 id 格式对不对。 */
    default boolean isValidSlotId(String slotId) {
        return slotId != null && DEFAULT_ID_PATTERN.matcher(slotId).matches();
    }

    /** 槽位 id 带组名（Trinkets 的 {@code hand/ring}），编辑器里讲 id 格式、讲怎么分配槽位的说明文字随之换说法。 */
    default boolean groupedSlotIds() {
        return false;
    }

    /** 把玩家某种槽的格子数改成 {@code count}，返回给玩家看的结果。 */
    Component setSlotCount(ServerPlayer player, String slotId, int count);
}
