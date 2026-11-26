package pers.roinflam.battlecorrection.client.trace;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.network.chat.Component;
import pers.roinflam.battlecorrection.config.ClothConfigScreen;
import pers.roinflam.battlecorrection.config.ConfigTraceHud;
import pers.roinflam.battlecorrection.trace.TraceConfig;

/**
 * 配置界面里伤害追踪的部分：「调试」分类末尾的 4 项服务端设置、最后的面板设置页、保存客户端配置。
 * 经 {@link ClothConfigScreen} 留的钩子挂上去，位置和顺序和以前写在界面里时一样。
 */
public final class TraceConfigEntries {

    private TraceConfigEntries() {
    }

    public static void install() {
        ClothConfigScreen.EXTRA_SAVERS.add(ConfigTraceHud.SPEC::save);
        ClothConfigScreen.EXTRA_DEBUG_ENTRIES.add(TraceConfigEntries::addDebugEntries);
        ClothConfigScreen.EXTRA_PAGES.add(TraceConfigEntries::addPanelPage);
    }

    private static void addDebugEntries(ConfigCategory category, ConfigEntryBuilder entryBuilder) {
        category.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.damageTraceOpOnly"),
                        TraceConfig.OP_ONLY.get())
                .setDefaultValue(false)
                .setTooltip(Component.translatable("config.battlecorrection.damageTraceOpOnly.tooltip"))
                .setSaveConsumer(TraceConfig.OP_ONLY::set)
                .build());

        category.addEntry(entryBuilder.startIntField(
                        Component.translatable("config.battlecorrection.damageTraceMaxMinutes"),
                        TraceConfig.MAX_MINUTES.get())
                .setDefaultValue(10)
                .setMin(1)
                .setMax(120)
                .setTooltip(Component.translatable("config.battlecorrection.damageTraceMaxMinutes.tooltip"))
                .setSaveConsumer(TraceConfig.MAX_MINUTES::set)
                .build());

        category.addEntry(entryBuilder.startIntField(
                        Component.translatable("config.battlecorrection.damageTraceMergeTicks"),
                        TraceConfig.MERGE_TICKS.get())
                .setDefaultValue(1)
                .setMin(0)
                .setMax(20)
                .setTooltip(Component.translatable("config.battlecorrection.damageTraceMergeTicks.tooltip"))
                .setSaveConsumer(TraceConfig.MERGE_TICKS::set)
                .build());

        category.addEntry(entryBuilder.startIntField(
                        Component.translatable("config.battlecorrection.damageTraceMaxDepth"),
                        TraceConfig.MAX_DEPTH.get())
                .setDefaultValue(8)
                .setMin(1)
                .setMax(32)
                .setTooltip(Component.translatable("config.battlecorrection.damageTraceMaxDepth.tooltip"))
                .setSaveConsumer(TraceConfig.MAX_DEPTH::set)
                .build());
    }

    private static void addPanelPage(ConfigBuilder builder, ConfigEntryBuilder entryBuilder) {
        ConfigCategory traceCategory = builder.getOrCreateCategory(
                Component.translatable("config.battlecorrection.category.damageTrace"));

        traceCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.damageTracePanel"),
                        ConfigTraceHud.ENABLED.get())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("config.battlecorrection.damageTracePanel.tooltip"))
                .setSaveConsumer(ConfigTraceHud.ENABLED::set)
                .build());

        traceCategory.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("config.battlecorrection.damageTraceCurrentOnly"),
                        ConfigTraceHud.CURRENT_ATTACK_ONLY.get())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("config.battlecorrection.damageTraceCurrentOnly.tooltip"))
                .setSaveConsumer(ConfigTraceHud.CURRENT_ATTACK_ONLY::set)
                .build());

        traceCategory.addEntry(entryBuilder.startEnumSelector(
                        Component.translatable("config.battlecorrection.damageTracePanelAnchor"),
                        ConfigTraceHud.Anchor.class, ConfigTraceHud.ANCHOR.get())
                .setDefaultValue(ConfigTraceHud.Anchor.MIDDLE_RIGHT)
                .setEnumNameProvider(a -> Component.translatable("config.battlecorrection.damageTracePanelAnchor."
                        + a.name().toLowerCase(java.util.Locale.ROOT)))
                .setTooltip(Component.translatable("config.battlecorrection.damageTracePanelAnchor.tooltip"))
                .setSaveConsumer(ConfigTraceHud.ANCHOR::set)
                .build());

        traceCategory.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("config.battlecorrection.damageTracePanelLines"),
                        ConfigTraceHud.LINES.get(), 1, 10)
                .setDefaultValue(5)
                .setTooltip(Component.translatable("config.battlecorrection.damageTracePanelLines.tooltip"))
                .setSaveConsumer(ConfigTraceHud.LINES::set)
                .build());

        traceCategory.addEntry(entryBuilder.startIntField(
                        Component.translatable("config.battlecorrection.damageTracePanelOffsetX"),
                        ConfigTraceHud.OFFSET_X.get())
                .setDefaultValue(4)
                .setMin(0)
                .setMax(1000)
                .setTooltip(Component.translatable("config.battlecorrection.damageTracePanelOffsetX.tooltip"))
                .setSaveConsumer(ConfigTraceHud.OFFSET_X::set)
                .build());

        traceCategory.addEntry(entryBuilder.startIntField(
                        Component.translatable("config.battlecorrection.damageTracePanelOffsetY"),
                        ConfigTraceHud.OFFSET_Y.get())
                .setDefaultValue(0)
                .setMin(-1000)
                .setMax(1000)
                .setTooltip(Component.translatable("config.battlecorrection.damageTracePanelOffsetY.tooltip"))
                .setSaveConsumer(ConfigTraceHud.OFFSET_Y::set)
                .build());
    }
}
