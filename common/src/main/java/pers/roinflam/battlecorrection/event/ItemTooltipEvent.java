package pers.roinflam.battlecorrection.event;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import pers.roinflam.battlecorrection.bus.Event;

import javax.annotation.Nullable;
import java.util.List;

/** 物品提示框生成之后，可以增删行。只在客户端发。 */
public abstract class ItemTooltipEvent extends Event {

    public abstract ItemStack getItemStack();

    /** 看提示框的玩家，没进世界时（主菜单、加载界面）为 null。 */
    @Nullable
    public abstract Player getEntity();

    /** 可修改的行列表。 */
    public abstract List<Component> getToolTip();

    public abstract TooltipFlag getFlags();
}
