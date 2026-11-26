package pers.roinflam.battlecorrection.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import pers.roinflam.battlecorrection.compat.slots.SlotBackends;
import pers.roinflam.battlecorrection.utils.LogUtil;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 命令注册入口
 * <p>
 * 没装饰品栏库时不注册 {@link CurioMarkCommand}（它的子命令全是给饰品栏用的）。
 * {@link ItemEditorCommand} 不依赖饰品栏库，始终注册。
 */
public final class ModCommands {

    /**
     * 平台模块追加的子命令（1.20.1 Forge 是伤害追踪），入口构造期登记；注册在 edit 之后、curio 之前，子命令顺序不变
     */
    public static final List<Consumer<CommandDispatcher<CommandSourceStack>>> EXTRA = new ArrayList<>();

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
        for (Consumer<CommandDispatcher<CommandSourceStack>> extra : EXTRA) {
            extra.accept(dispatcher);
        }

        if (SlotBackends.present()) {
            CurioMarkCommand.register(dispatcher);
            LogUtil.info("已注册 /battlecorrection curio 命令");
        } else {
            LogUtil.info("未检测到饰品栏库（Curios / Trinkets），跳过 /battlecorrection curio 命令注册");
        }
    }
}
