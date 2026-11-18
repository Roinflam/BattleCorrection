package pers.roinflam.battlecorrection.client.trace;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import pers.roinflam.battlecorrection.client.editor.EditorTheme;
import pers.roinflam.battlecorrection.config.ConfigTraceHud;
import pers.roinflam.battlecorrection.trace.TraceMath;
import pers.roinflam.battlecorrection.trace.TraceRecord;
import pers.roinflam.battlecorrection.trace.TraceStep;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 追踪开着时屏幕一侧的小面板：最近几次伤害，每次两行（谁打谁、初始 → 最终；改动最大的一步是谁）
 */
public final class DamageTraceHud implements IGuiOverlay {

    public static final DamageTraceHud INSTANCE = new DamageTraceHud();

    private static final int PAD = 4;
    private static final int HEADER_H = 12;
    private static final int ENTRY_H = 21;
    private static final int LINE = 10;
    private static final int DELTA_GAP = 4;
    private static final int MIN_W = 150;
    private static final int MAX_W = 220;
    /**
     * 追踪关掉以后面板再留几秒，免得最后一下刚打完就消失
     */
    private static final long LINGER_MS = 8000L;
    /**
     * 竖直方向给快捷栏、经验条、聊天输入框留出的空间
     */
    private static final int BOTTOM_RESERVED = 48;

    private DamageTraceHud() {
    }

    @Override
    public void render(@Nonnull ForgeGui gui, @Nonnull GuiGraphics g, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (!ConfigTraceHud.ENABLED.get() || mc.options.hideGui || mc.options.renderDebug || mc.player == null
                || mc.screen instanceof DamageTraceScreen) {
            return;
        }
        boolean tracing = DamageTraceClient.secondsLeft() > 0;
        List<TraceRecord> all = DamageTraceClient.records();
        long lastAt = all.isEmpty() ? 0L : all.get(0).receivedAt;
        List<TraceRecord> records = DamageTraceClient.view();
        if (!tracing && System.currentTimeMillis() - Math.max(lastAt, DamageTraceClient.activeUntil()) > LINGER_MS) {
            return;
        }

        Font font = mc.font;
        int w = Math.max(MIN_W, Math.min(MAX_W, screenWidth * 28 / 100));
        int maxEntries = Math.max(1, (screenHeight - BOTTOM_RESERVED - HEADER_H - 2 * PAD - 4) / ENTRY_H);
        int n = Math.min(Math.min(ConfigTraceHud.LINES.get(), maxEntries), Math.max(1, records.size()));
        int h = PAD + HEADER_H + n * ENTRY_H + PAD - 2;

        ConfigTraceHud.Anchor anchor = ConfigTraceHud.ANCHOR.get();
        boolean right = anchor == ConfigTraceHud.Anchor.TOP_RIGHT || anchor == ConfigTraceHud.Anchor.MIDDLE_RIGHT;
        boolean middle = anchor == ConfigTraceHud.Anchor.MIDDLE_LEFT || anchor == ConfigTraceHud.Anchor.MIDDLE_RIGHT;
        int offX = ConfigTraceHud.OFFSET_X.get();
        int x = right ? screenWidth - offX - w : offX;
        // 右上角是原版药水效果图标的位置，往下让开两排
        int topY = right ? 52 : 4;
        int y = (middle ? (screenHeight - h) / 2 : topY) + ConfigTraceHud.OFFSET_Y.get();
        x = clamp(x, 0, screenWidth - w);
        y = clamp(y, 0, screenHeight - BOTTOM_RESERVED - h);

        // 聊天栏把文字画在 z=50，不往前挪的话面板和聊天栏重叠的那块会被深度测试吃掉
        g.pose().pushPose();
        g.pose().translate(0F, 0F, 200F);
        renderPanel(g, font, records, tracing, x, y, w, h, n, right);
        g.pose().popPose();
    }

    private static void renderPanel(@Nonnull GuiGraphics g, @Nonnull Font font, @Nonnull List<TraceRecord> records, boolean tracing,
                                    int x, int y, int w, int h, int n, boolean right) {
        Minecraft mc = Minecraft.getInstance();
        EditorTheme.rect(g, x, y, w, h, 0xB00B1116);
        EditorTheme.rect(g, x, y, w, 1, EditorTheme.PANEL_BORDER);
        EditorTheme.rect(g, x, y + h - 1, w, 1, EditorTheme.PANEL_BORDER);
        EditorTheme.rect(g, right ? x + w - 1 : x, y, 1, h, EditorTheme.PANEL_BORDER);

        int innerX = x + PAD + 2;
        int innerW = w - 2 * PAD - 4;
        int ty = y + PAD;
        Component title = Component.translatable("battlecorrection.trace.hud.title");
        g.drawString(font, title, innerX, ty, EditorTheme.ACCENT_HI, false);
        Component status = tracing ? Component.literal(clock(DamageTraceClient.secondsLeft()))
                : Component.translatable("battlecorrection.trace.hud.stopped");
        Component key = DamageTraceClient.KEY_OPEN.isUnbound() ? Component.empty()
                : Component.translatable("battlecorrection.trace.hud.key", DamageTraceClient.KEY_OPEN.getTranslatedKeyMessage());
        Component right1 = key.getString().isEmpty() ? status : Component.empty().append(key).append("  ").append(status);
        int rw = Math.min(font.width(right1), innerW - font.width(title) - 8);
        drawClipped(g, font, right1, innerX + innerW - rw, ty, rw, EditorTheme.TEXT_DIM);
        EditorTheme.rect(g, innerX, ty + 10, innerW, 1, EditorTheme.DIVIDER);

        int ey = y + PAD + HEADER_H;
        if (records.isEmpty()) {
            drawClipped(g, font, Component.translatable("battlecorrection.trace.hud.waiting"), innerX, ey + (ENTRY_H - 8) / 2, innerW,
                    EditorTheme.TEXT_MUTED);
            return;
        }
        UUID self = mc.player.getUUID();
        for (int i = 0; i < n; i++) {
            renderEntry(g, font, records.get(i), self, innerX, ey, innerW);
            ey += ENTRY_H;
        }
    }

    private static void renderEntry(@Nonnull GuiGraphics g, @Nonnull Font font, @Nonnull TraceRecord r, @Nonnull UUID self,
                                    int x, int y, int w) {
        boolean out = self.equals(r.attackerId) && !self.equals(r.victimId);
        boolean applied = r.outcome == TraceRecord.Outcome.APPLIED;
        TraceStep big = biggest(r);
        int accent = big != null ? DamageTraceScreen.colorOf(big) : EditorTheme.TEXT_DIM;
        EditorTheme.rect(g, x - 4, y + 1, 2, ENTRY_H - 3, accent);

        int indent = DamageTraceScreen.indentOf(r);
        if (indent > 0) {
            g.drawString(font, "↳", x + indent - DamageTraceScreen.INDENT, y + 1, EditorTheme.TEXT_DIM, false);
        }
        DamageTraceScreen.Summary sum = DamageTraceScreen.summarize(r);
        String start = TraceMath.fmt(sum.dealt());
        String value = applied ? start + " → " + TraceMath.fmt(DamageTraceScreen.dealt(r)) : start + " → 0";
        int valueColor = applied ? (out ? DamageTraceScreen.COLOR_UP : EditorTheme.DANGER) : EditorTheme.TEXT_DIM;
        int vw = font.width(value);
        int warnW = r.reconciled ? 0 : font.width("⚠") + 3;
        g.drawString(font, value, x + w - vw, y + 1, valueColor, false);
        if (warnW > 0) {
            g.drawString(font, "⚠", x + w - vw - warnW, y + 1, EditorTheme.WARNING, false);
        }
        Component head = Component.translatable("battlecorrection.trace.chat.in", r.attacker, r.victim);
        drawClipped(g, font, head, x + indent, y + 1, w - indent - vw - warnW - 6, EditorTheme.TEXT);

        Component detail;
        if (!applied && big == null) {
            detail = r.outcomeText;
        } else if (big == null) {
            detail = Component.translatable("battlecorrection.trace.hud.no_change");
        } else {
            detail = Component.translatable("battlecorrection.trace.hud.biggest", DamageTraceScreen.subject(big), big.what());
        }
        // 右边列加、减各自的合计，这样上一行的初始值加上它们正好等于最终值；说明太长时只截说明
        int dx = x + w;
        if (sum.down() < 0F) {
            dx = drawDelta(g, font, sum.down(), dx, y + 1 + LINE, DamageTraceScreen.COLOR_DOWN);
        }
        if (sum.up() > 0F) {
            dx = drawDelta(g, font, sum.up(), dx, y + 1 + LINE, DamageTraceScreen.COLOR_UP);
        }
        drawClipped(g, font, detail, x + indent, y + 1 + LINE, dx - x - indent, EditorTheme.TEXT_MUTED);
    }

    private static int drawDelta(@Nonnull GuiGraphics g, @Nonnull Font font, float delta, int right, int y, int color) {
        String text = TraceMath.signed(delta);
        int left = right - font.width(text);
        g.drawString(font, text, left, y, color, false);
        return left - DELTA_GAP;
    }

    /**
     * 改动最大的一步。攻击方的起始值（基础攻击力、发起伤害）不算改动，说明行也不算
     */
    @Nullable
    static TraceStep biggest(@Nonnull TraceRecord r) {
        TraceStep best = null;
        // 从「打出」之后算起，和详情界面的结论带一致（枪的穿甲、法术抗性这类在进入受伤处理前就算掉了）
        for (TraceStep s : r.steps.subList(DamageTraceScreen.afterAttack(r), r.steps.size())) {
            // 攻击方那几步（攻击力、蓄力、附魔）已经算在初始值里，面板只关心之后谁改了数
            if (s.kind() == TraceStep.Kind.INFO || s.kind() == TraceStep.Kind.ATTACKER) {
                continue;
            }
            if (s.delta() != 0F && (best == null || Math.abs(s.delta()) > Math.abs(best.delta()))) {
                best = s;
            }
        }
        return best;
    }

    @Nonnull
    private static String clock(int seconds) {
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(Math.max(min, max), v));
    }

    static void drawClipped(@Nonnull GuiGraphics g, @Nonnull Font font, @Nonnull Component c, int x, int y, int maxW, int color) {
        if (maxW <= 0) {
            return;
        }
        if (font.width(c) <= maxW) {
            g.drawString(font, c, x, y, color, false);
            return;
        }
        FormattedText cut = font.substrByWidth(c, Math.max(0, maxW - font.width("…")));
        g.drawString(font, Language.getInstance().getVisualOrder(FormattedText.composite(cut, FormattedText.of("…"))),
                x, y, color, false);
    }
}
