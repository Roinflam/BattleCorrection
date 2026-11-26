package pers.roinflam.battlecorrection.event.impl;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import pers.roinflam.battlecorrection.event.ItemTooltipEvent;

public final class ItemTooltipEventImpl extends ItemTooltipEvent {

    private final ItemStack itemStack;
    private final Player entity;
    private final List<Component> toolTip;
    private final TooltipFlag flags;

    public ItemTooltipEventImpl(ItemStack itemStack, Player entity, List<Component> toolTip, TooltipFlag flags) {
        this.itemStack = itemStack;
        this.entity = entity;
        this.toolTip = toolTip;
        this.flags = flags;
    }

    @Override
    public ItemStack getItemStack() {
        return itemStack;
    }

    @Override
    @Nullable
    public Player getEntity() {
        return entity;
    }

    @Override
    public List<Component> getToolTip() {
        return toolTip;
    }

    @Override
    public TooltipFlag getFlags() {
        return flags;
    }
}
