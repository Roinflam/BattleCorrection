package pers.roinflam.battlecorrection.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import pers.roinflam.battlecorrection.compat.slots.SlotBackends;
import pers.roinflam.battlecorrection.utils.LogUtil;

import javax.annotation.Nonnull;

/**
 * 命令注册入口
 * <p>
 * 没装饰品栏库时不注册 {@link CurioMarkCommand}（它的子命令全是给饰品栏用的）。
 * {@link ItemEditorCommand} 不依赖 Curios，始终注册。
 */
public final class ModCommands {

    private ModCommands() {
    }

    /**
     * 服务器注册命令时由平台入口调用（每次开服、/reload 都会调）
     *
     * @param dispatcher 命令分发器
     */
    public static void register(@Nonnull CommandDispatcher<CommandSourceStack> dispatcher) {
        ItemEditorCommand.register(dispatcher);
        LogUtil.info("已注册 /battlecorrection edit 命令");

        if (SlotBackends.present()) {
            CurioMarkCommand.register(dispatcher);
            LogUtil.info("已注册 /battlecorrection curio 命令");
        } else {
            LogUtil.info("未检测到饰品栏库（Curios / Trinkets），跳过 /battlecorrection curio 命令注册");
        }
    }
}
