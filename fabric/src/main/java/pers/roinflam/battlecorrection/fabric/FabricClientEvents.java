package pers.roinflam.battlecorrection.fabric;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import pers.roinflam.battlecorrection.bus.BattleBus;
import pers.roinflam.battlecorrection.bus.EventPriority;
import pers.roinflam.battlecorrection.client.event.ClientTickEvent;
import pers.roinflam.battlecorrection.client.event.ContainerKeyPressedEvent;
import pers.roinflam.battlecorrection.client.event.impl.ClientTickPostEventImpl;
import pers.roinflam.battlecorrection.client.event.impl.ContainerKeyPressedEventImpl;
import pers.roinflam.battlecorrection.event.ItemTooltipEvent;
import pers.roinflam.battlecorrection.event.impl.ItemTooltipEventImpl;

import java.util.List;

/** 客户端事件在 Fabric 上的来源，全走 Fabric API 回调。只由客户端入口调用。 */
public final class FabricClientEvents {

    /**
     * 提示框的 LOWEST 档放进这个阶段，排在默认阶段之后：NeoForge 上 LOWEST 的监听在别的模组默认档之后跑，
     * 追加的行在最下面。其余四档留在默认阶段。
     */
    private static final ResourceLocation TOOLTIP_LOWEST_PHASE =
            ResourceLocation.fromNamespaceAndPath("battlecorrection", "lowest");

    private static final EventPriority[] TOOLTIP_DEFAULT_PHASES = {
            EventPriority.HIGHEST, EventPriority.HIGH, EventPriority.NORMAL, EventPriority.LOW};

    private FabricClientEvents() {
    }

    public static void init() {
        BattleBus.provide(ItemTooltipEvent.class, ClientTickEvent.Post.class, ContainerKeyPressedEvent.class);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (BattleBus.hasListeners(ClientTickPostEventImpl.class)) {
                BattleBus.post(new ClientTickPostEventImpl());
            }
        });

        ItemTooltipCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, TOOLTIP_LOWEST_PHASE);
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (BattleBus.hasListeners(ItemTooltipEventImpl.class)) {
                ItemTooltipEventImpl event = tooltipEvent(stack, flag, lines);
                for (EventPriority priority : TOOLTIP_DEFAULT_PHASES) {
                    BattleBus.postPhase(event, priority);
                }
            }
        });
        ItemTooltipCallback.EVENT.register(TOOLTIP_LOWEST_PHASE, (stack, context, flag, lines) -> {
            if (BattleBus.hasListeners(ItemTooltipEventImpl.class)) {
                BattleBus.postPhase(tooltipEvent(stack, flag, lines), EventPriority.LOWEST);
            }
        });

        // 每个容器界面初始化时挂一次；Fabric 重新初始化界面前会清掉这个界面上挂过的回调，不会重复
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof AbstractContainerScreen<?>) {
                ScreenKeyboardEvents.afterKeyPress(screen).register((s, key, scancode, modifiers) -> {
                    if (!handledByContainer(client.options, key, scancode)) {
                        BattleBus.post(new ContainerKeyPressedEventImpl(s, key, scancode, modifiers));
                    }
                });
            }
        });
    }

    /** Fabric 的回调不带玩家，取当前客户端玩家（没进世界时为 null，和 NeoForge 一样允许为空）。 */
    private static ItemTooltipEventImpl tooltipEvent(ItemStack stack, TooltipFlag flag, List<Component> lines) {
        Player player = Minecraft.getInstance().player;
        return new ItemTooltipEventImpl(stack, player, lines, flag);
    }

    /**
     * NeoForge 的 {@code ScreenEvent.KeyPressed.Post} 只在界面没处理这个键时发；Fabric 的 {@code afterKeyPress}
     * 不管界面处理没处理都来，原版容器界面的 {@code keyPressed} 又总是返回 true。
     * 这里把容器界面自己会处理的几个键（背包、丢弃、副手交换、选取方块、快捷栏 1～9）拦掉，其余照发。
     * 输入框里打字由监听自己判。
     */
    private static boolean handledByContainer(Options options, int key, int scancode) {
        if (options.keyInventory.matches(key, scancode)
                || options.keyDrop.matches(key, scancode)
                || options.keySwapOffhand.matches(key, scancode)
                || options.keyPickItem.matches(key, scancode)) {
            return true;
        }
        for (KeyMapping hotbar : options.keyHotbarSlots) {
            if (hotbar.matches(key, scancode)) {
                return true;
            }
        }
        return false;
    }
}
