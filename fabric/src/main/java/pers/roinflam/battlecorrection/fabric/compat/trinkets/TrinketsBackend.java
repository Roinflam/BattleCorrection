package pers.roinflam.battlecorrection.fabric.compat.trinkets;

import dev.emi.trinkets.api.SlotGroup;
import dev.emi.trinkets.api.SlotType;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.data.EntitySlotLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import pers.roinflam.battlecorrection.compat.slots.SlotBackend;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Trinkets 3.10.0（1.21.1）后端。槽位 id 是 Trinkets 的 {@code 组/槽}，如 {@code hand/ring}。 */
final class TrinketsBackend implements SlotBackend {

    /** Trinkets 自带定义的 12 种槽位，和 data/trinkets/slots 下的追加文件一一对应 */
    static final List<String> BUILTIN_SLOTS = List.of(
            "chest/back", "chest/cape", "chest/necklace", "feet/aglet", "feet/shoes", "hand/glove",
            "hand/ring", "head/face", "head/hat", "legs/belt", "offhand/glove", "offhand/ring");

    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_.\\-]{1,32}/[a-z0-9_.\\-]{1,32}");

    private static final TagKey<Item> TAG_ALL = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("trinkets", "all"));

    @Override
    public boolean present() {
        return true;
    }

    /**
     * Trinkets 没有列出全部槽位定义的公开接口，这里取自带的 12 种加上分配给任意实体类型的。
     * 只定义了、没分配给任何实体的别家槽位列不出来，那种槽位本来也没人能戴。
     */
    @Override
    public Collection<String> slotIds(boolean client) {
        EntitySlotLoader loader = loader(client);
        Set<String> ids = new TreeSet<>(BUILTIN_SLOTS);
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            addIds(ids, loader.getEntitySlots(type));
        }
        return ids;
    }

    @Override
    public Collection<String> playerSlotIds(boolean client) {
        Set<String> ids = new TreeSet<>();
        addIds(ids, loader(client).getEntitySlots(EntityType.PLAYER));
        return ids;
    }

    @Override
    public String slotNameKey(String slotId) {
        return "trinkets.slot." + slotId.replace('/', '.');
    }

    /** 只看 Trinkets 的标签谓词（trinkets:组/槽、trinkets:all），别的谓词要具体的格子和实体才能问。 */
    @Override
    public Set<String> validSlots(ItemStack stack, boolean client) {
        Set<String> result = new LinkedHashSet<>();
        boolean all = stack.is(TAG_ALL);
        for (String id : slotIds(client)) {
            if (all || stack.is(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("trinkets", id)))) {
                result.add(id);
            }
        }
        return result;
    }

    @Override
    public boolean hasInventory(Player player) {
        Map<String, Map<String, TrinketInventory>> inventories = TrinketsAccess.inventories(player);
        return inventories != null && inventories.values().stream().anyMatch(group -> !group.isEmpty());
    }

    @Override
    public Map<String, Integer> slotCounts(Player player) {
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, Map<String, TrinketInventory>> inventories = TrinketsAccess.inventories(player);
        if (inventories != null) {
            for (Map<String, TrinketInventory> group : inventories.values()) {
                for (TrinketInventory inventory : group.values()) {
                    counts.put(inventory.getSlotType().getId(), inventory.getContainerSize());
                }
            }
        }
        return counts;
    }

    @Override
    public boolean isValidSlotId(String slotId) {
        return slotId != null && ID_PATTERN.matcher(slotId).matches();
    }

    @Override
    public boolean groupedSlotIds() {
        return true;
    }

    @Override
    public Component setSlotCount(ServerPlayer player, String slotId, int count) {
        return TrinketsSlotCounts.set(player, slotId, count);
    }

    private static EntitySlotLoader loader(boolean client) {
        return client ? EntitySlotLoader.CLIENT : EntitySlotLoader.SERVER;
    }

    private static void addIds(Set<String> ids, Map<String, SlotGroup> groups) {
        for (SlotGroup group : groups.values()) {
            for (SlotType type : group.getSlots().values()) {
                ids.add(type.getId());
            }
        }
    }
}
