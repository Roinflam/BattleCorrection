package pers.roinflam.battlecorrection.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 伤害追踪小面板的显示设置，只在客户端生效（battlecorrection-client.toml）
 */
public class ConfigTraceHud {

    public enum Anchor {
        TOP_LEFT, MIDDLE_LEFT, TOP_RIGHT, MIDDLE_RIGHT
    }

    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.EnumValue<Anchor> ANCHOR;
    public static final ForgeConfigSpec.IntValue LINES;
    public static final ForgeConfigSpec.IntValue OFFSET_X;
    public static final ForgeConfigSpec.IntValue OFFSET_Y;
    public static final ForgeConfigSpec.BooleanValue DETAIL_VIEW;
    public static final ForgeConfigSpec.BooleanValue CURRENT_ATTACK_ONLY;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment(
                "===============================================================",
                "Damage Trace Panel - 伤害追踪面板",
                "==============================================================="
        ).push("damageTracePanel");

        ENABLED = builder
                .comment(
                        "[EN] Show the damage trace panel while tracing is on",
                        "[中文] 开启伤害追踪时显示屏幕侧边的小面板"
                )
                .define("enabled", true);

        ANCHOR = builder
                .comment(
                        "[EN] Screen position of the panel: TOP_LEFT, MIDDLE_LEFT, TOP_RIGHT, MIDDLE_RIGHT",
                        "[中文] 面板位置：TOP_LEFT 左上、MIDDLE_LEFT 左侧居中、TOP_RIGHT 右上、MIDDLE_RIGHT 右侧居中"
                )
                .defineEnum("anchor", Anchor.MIDDLE_RIGHT);

        LINES = builder
                .comment(
                        "[EN] How many recent hits the panel lists",
                        "[中文] 面板列出最近几次伤害"
                )
                .defineInRange("lines", 5, 1, 10);

        OFFSET_X = builder
                .comment(
                        "[EN] Horizontal offset from the anchored edge, in GUI pixels (positive moves toward the screen center)",
                        "[中文] 距所在边缘的水平偏移（界面像素，正数向屏幕中间移动）"
                )
                .defineInRange("offsetX", 4, 0, 1000);

        OFFSET_Y = builder
                .comment(
                        "[EN] Vertical offset in GUI pixels (positive moves down)",
                        "[中文] 垂直偏移（界面像素，正数向下移动）"
                )
                .defineInRange("offsetY", 0, -1000, 1000);

        DETAIL_VIEW = builder
                .comment(
                        "[EN] Open the damage trace screen in the detailed view (event and method names, mixin priorities)",
                        "[中文] 伤害流水界面默认使用详细视图（显示事件和方法原名、mixin 优先级）"
                )
                .define("detailView", false);

        CURRENT_ATTACK_ONLY = builder
                .comment(
                        "[EN] Show only the latest attack: when a new attack arrives, the panel and the list drop the previous one",
                        "     Dealt and received damage each keep their latest attack. false = keep the recent history",
                        "[中文] 只看本次攻击：新的一次攻击到来时，面板和列表不再显示上一次",
                        "     打出和受到的伤害各保留最近一次。false = 保留最近的历史记录"
                )
                .define("currentAttackOnly", true);

        builder.pop();
        SPEC = builder.build();
    }
}
