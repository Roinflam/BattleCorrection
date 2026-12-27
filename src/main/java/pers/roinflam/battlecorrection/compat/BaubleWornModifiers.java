package pers.roinflam.battlecorrection.compat;

import com.google.common.collect.MapMaker;
import net.minecraft.entity.ai.attributes.AbstractAttributeMap;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import pers.roinflam.battlecorrection.config.ConfigBaubles;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 属性表和本模组的数值计算要复用同一份去重结果。
public final class BaubleWornModifiers {

    private static final Map<EntityPlayer, WornState> SERVER = new MapMaker().weakKeys().makeMap();
    private static final Map<EntityPlayer, WornState> CLIENT = new MapMaker().weakKeys().makeMap();

    private BaubleWornModifiers() {
    }

    /**
     * 一条要生效的属性
     */
    private static final class Worn {
        final String attributeName;
        final AttributeModifier modifier;

        Worn(@Nonnull String attributeName, @Nonnull AttributeModifier modifier) {
            this.attributeName = attributeName;
            this.modifier = modifier;
        }
    }

    private static final class WornState {
        final List<ItemStack> seen = new ArrayList<>();
        final List<List<Worn>> computed = new ArrayList<>();
        final Map<String, Worn> active = new LinkedHashMap<>();
        final Map<String, Worn> applied = new HashMap<>();
        final Map<String, Double> caps = new HashMap<>();
        String[] capSource = new String[0];
        ConfigBaubles.BaubleNbtAttributes mode;
        boolean dirty;

        void updateCaps(String[] source) {
            capSource = source.clone();
            caps.clear();
            for (String line : source) {
                int eq = line.lastIndexOf('=');
                if (eq <= 0) {
                    continue;
                }
                try {
                    double cap = Double.parseDouble(line.substring(eq + 1).trim());
                    if (cap >= 0 && Double.isFinite(cap)) {
                        caps.put(line.substring(0, eq).trim(), cap);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    /**
     * 汇总饰品栏里某个属性的全部修饰符数值（给 AttributesUtil）
     *
     * @param player        玩家
     * @param handler       玩家的饰品栏
     * @param attributeName 属性名
     * @return 数组 [加法, 基础乘, 总计乘]，每个都是新建的列表
     */
    @Nonnull
    public static List<Double>[] collect(@Nonnull EntityPlayer player, @Nonnull IItemHandler handler,
                                         @Nonnull String attributeName) {
        List<Double>[] result = emptyResult();
        WornState state = refresh(player, handler);
        for (Worn worn : state.active.values()) {
            if (worn.attributeName.equals(attributeName)) {
                result[worn.modifier.getOperation()].add(worn.modifier.getAmount());
            }
        }
        return result;
    }

    /**
     * 新建一个空结果
     *
     * @return 数组 [加法, 基础乘, 总计乘]
     */
    @Nonnull
    @SuppressWarnings("unchecked")
    public static List<Double>[] emptyResult() {
        List<Double>[] result = new List[3];
        result[0] = new ArrayList<>();
        result[1] = new ArrayList<>();
        result[2] = new ArrayList<>();
        return result;
    }

    public static void syncAttributeMap(@Nonnull EntityPlayer player, @Nonnull IItemHandler handler) {
        WornState state = refresh(player, handler);
        if (!state.dirty) {
            return;
        }
        AbstractAttributeMap map = player.getAttributeMap();
        state.applied.entrySet().removeIf(entry -> {
            Worn old = entry.getValue();
            Worn current = state.active.get(entry.getKey());
            if (current != null && sameValue(old.modifier, current.modifier)) {
                return false;
            }
            IAttributeInstance instance = map.getAttributeInstanceByName(old.attributeName);
            if (instance != null && instance.getModifier(old.modifier.getID()) == old.modifier) {
                instance.removeModifier(old.modifier.getID());
            }
            return true;
        });
        for (Map.Entry<String, Worn> entry : state.active.entrySet()) {
            Worn worn = entry.getValue();
            IAttributeInstance instance = map.getAttributeInstanceByName(worn.attributeName);
            if (instance == null) {
                continue;
            }
            AttributeModifier existing = instance.getModifier(worn.modifier.getID());
            if (existing == null) {
                instance.applyModifier(worn.modifier);
                state.applied.put(entry.getKey(), worn);
            } else if (sameValue(existing, worn.modifier)) {
                state.applied.put(entry.getKey(), new Worn(worn.attributeName, existing));
            }
        }
        state.dirty = false;
    }

    static boolean owns(@Nonnull EntityPlayer player, @Nonnull String attributeName, @Nonnull UUID id) {
        WornState state = (player.world.isRemote ? CLIENT : SERVER).get(player);
        if (state == null) {
            return false;
        }
        String key = attributeName + '|' + id;
        return state.active.containsKey(key) || state.applied.containsKey(key);
    }

    private static boolean sameValue(AttributeModifier a, AttributeModifier b) {
        return a.getOperation() == b.getOperation() && Double.compare(a.getAmount(), b.getAmount()) == 0;
    }

    public static void forget(@Nonnull EntityPlayer player) {
        (player.world.isRemote ? CLIENT : SERVER).remove(player);
    }

    /**
     * 按饰品栏当前内容刷新缓存：物品变了的格子重算，其余不动
     *
     * @param player  玩家
     * @param handler 饰品栏
     * @return 缓存
     */
    @Nonnull
    private static WornState refresh(@Nonnull EntityPlayer player, @Nonnull IItemHandler handler) {
        Map<EntityPlayer, WornState> states = player.world.isRemote ? CLIENT : SERVER;
        WornState state = states.computeIfAbsent(player, ignored -> new WornState());
        ConfigBaubles.BaubleNbtAttributes mode = ConfigBaubles.baubleNbtAttributes;
        String[] limits = ConfigBaubles.baubleAttributeCaps;
        boolean capsChanged = !Arrays.equals(state.capSource, limits);
        if (capsChanged) {
            state.updateCaps(limits);
        }
        boolean modeChanged = state.mode != mode || capsChanged;
        state.mode = mode;

        int slots = handler.getSlots();
        boolean changed = state.seen.size() != slots;
        while (state.seen.size() > slots) {
            int last = state.seen.size() - 1;
            state.seen.remove(last);
            state.computed.remove(last);
        }
        while (state.seen.size() < slots) {
            state.seen.add(ItemStack.EMPTY);
            state.computed.add(Collections.<Worn>emptyList());
        }

        for (int i = 0; i < slots; i++) {
            ItemStack current = handler.getStackInSlot(i);
            if (!modeChanged && ItemStack.areItemStacksEqual(current, state.seen.get(i))) {
                continue;
            }
            state.seen.set(i, current.isEmpty() ? ItemStack.EMPTY : current.copy());
            state.computed.set(i, compute(current, i, mode, state.caps));
            changed = true;
        }
        if (changed) {
            state.active.clear();
            for (List<Worn> slot : state.computed) {
                for (Worn worn : slot) {
                    state.active.putIfAbsent(worn.attributeName + '|' + worn.modifier.getID(), worn);
                }
            }
            state.dirty = true;
        }
        return state;
    }

    @Nonnull
    private static List<Worn> compute(@Nonnull ItemStack stack, int index, @Nonnull ConfigBaubles.BaubleNbtAttributes mode,
                                      @Nonnull Map<String, Double> caps) {
        if (stack.isEmpty()) {
            return Collections.emptyList();
        }
        String slotType = BaubleMark.slotTypeAt(index);
        List<Worn> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        // a) 命令写上去的附加属性
        for (BaubleMark.ModifierEntry entry : BaubleMark.getModifiers(stack)) {
            if (entry.appliesTo(slotType)) {
                add(result, seen, entry.attributeName(), BaubleMark.forSlot(entry.modifier(), caps.get(entry.attributeName())));
            }
        }

        // b) 物品自身的属性：标记物品一律算上，普通饰品按配置
        ConfigBaubles.BaubleNbtAttributes ownMode = BaubleMark.isMarked(stack) ? ConfigBaubles.BaubleNbtAttributes.ALL : mode;
        if (ownMode != ConfigBaubles.BaubleNbtAttributes.OFF) {
            boolean modOnly = ownMode == ConfigBaubles.BaubleNbtAttributes.MOD_ONLY;
            for (BaubleMark.ItemModifier item : BaubleMark.collectItemModifiers(stack)) {
                if (modOnly && !BaubleMark.isModAttribute(item.attributeName())) {
                    continue;
                }
                add(result, seen, item.attributeName(), BaubleMark.forSlot(item.modifier(), caps.get(item.attributeName())));
            }
        }
        return result.isEmpty() ? Collections.<Worn>emptyList() : result;
    }

    /**
     * 加一条，同一属性的同一 UUID 只留第一条
     *
     * @param result        结果
     * @param seen          已有的"属性名|UUID"
     * @param attributeName 属性名
     * @param modifier      修饰符
     */
    private static void add(@Nonnull List<Worn> result, @Nonnull Set<String> seen,
                            @Nonnull String attributeName, @Nonnull AttributeModifier modifier) {
        if (modifier.getAmount() == 0) {
            return;
        }
        if (seen.add(attributeName + '|' + modifier.getID())) {
            result.add(new Worn(attributeName, modifier));
        }
    }

}
