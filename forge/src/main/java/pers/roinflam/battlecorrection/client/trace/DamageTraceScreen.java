package pers.roinflam.battlecorrection.client.trace;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import pers.roinflam.battlecorrection.client.editor.EditorTheme;
import pers.roinflam.battlecorrection.client.editor.widget.FlatButton;
import pers.roinflam.battlecorrection.trace.TraceMath;
import pers.roinflam.battlecorrection.trace.TraceRecord;
import pers.roinflam.battlecorrection.trace.TraceStep;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 伤害流水界面：左边最近的伤害，右边选中那次从打出到扣血的每一步
 */
public class DamageTraceScreen extends Screen {

    private static final int MARGIN = 8;
    private static final int PAD = 8;
    // 左右留到四角准线（panel 画在 4..18 像素）外面
    private static final int PAD_X = 20;
    private static final int MAX_WIDTH = 760;
    private static final int HEADER_H = 20;
    private static final int BUTTON_H = 16;
    private static final int ITEM_H = 24;
    private static final int ROW_H = 31;
    private static final int GROUP_H = 13;
    private static final int GAP = 6;

    static final int COLOR_ATTACKER = 0xFF8FB8FF;
    static final int COLOR_VANILLA = EditorTheme.TEXT_MUTED;
    static final int COLOR_UP = 0xFFFFA24C;
    static final int COLOR_DOWN = EditorTheme.SUCCESS;
    static final int COLOR_INFO = EditorTheme.TEXT_DIM;
    static final int COLOR_CANCEL = EditorTheme.DANGER;
    static final int COLOR_UNKNOWN = 0xFFE07CFF;

    private enum Filter {
        ALL("battlecorrection.trace.ui.filter.all"),
        OUT("battlecorrection.trace.ui.filter.out"),
        IN("battlecorrection.trace.ui.filter.in");

        final String key;

        Filter(String key) {
            this.key = key;
        }
    }

    private Filter filter = Filter.ALL;
    private int selectedId;
    private boolean followLatest;
    private int listScroll;
    private int flowScroll;
    private List<TraceRecord> visible = new ArrayList<>();
    private final List<FlatButton> filterButtons = new ArrayList<>();

    // 布局（init 里算）
    private int px, py, pw, ph;
    private int listX, listY, listW, listH;
    private int detailX, detailY, detailW, detailH;
    private int flowY, flowH;

    public DamageTraceScreen(int recordId) {
        super(Component.translatable("battlecorrection.trace.ui.title"));
        this.selectedId = recordId;
        this.followLatest = recordId < 0;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 2 * MARGIN, MAX_WIDTH);
        ph = height - 2 * MARGIN;
        px = (width - pw) / 2;
        py = MARGIN;

        int innerX = px + PAD_X;
        int innerW = pw - 2 * PAD_X;
        listW = Math.max(120, Math.min(200, innerW * 32 / 100));
        listX = innerX;
        int tabsY = py + PAD + HEADER_H;
        listY = tabsY + BUTTON_H + GAP;
        int bottomButtonsY = py + ph - PAD - BUTTON_H;
        listH = bottomButtonsY - GAP - listY;

        detailX = listX + listW + GAP + 2;
        detailW = px + pw - PAD_X - detailX;
        detailY = tabsY;
        detailH = py + ph - PAD - detailY;

        filterButtons.clear();
        int bw = (listW - 2 * 2) / 3;
        for (int i = 0; i < Filter.values().length; i++) {
            Filter f = Filter.values()[i];
            // 三个按钮等宽，余数给最后一个，右边缘和列表对齐
            int w = i == 2 ? listW - 2 * (bw + 2) : bw;
            FlatButton b = new FlatButton(listX + i * (bw + 2), tabsY, w, BUTTON_H, Component.translatable(f.key), () -> {
                filter = f;
                listScroll = 0;
                refresh();
            });
            filterButtons.add(b);
            addRenderableWidget(b);
        }
        int half = (listW - 2) / 2;
        addRenderableWidget(new FlatButton(listX, bottomButtonsY, half, BUTTON_H,
                Component.translatable("battlecorrection.trace.ui.toggle"), this::toggleTracing)
                .tooltip(Component.translatable("battlecorrection.trace.ui.toggle_hover")));
        addRenderableWidget(new FlatButton(listX + half + 2, bottomButtonsY, listW - half - 2, BUTTON_H,
                Component.translatable("battlecorrection.trace.ui.clear"), () -> {
            DamageTraceClient.clear();
            refresh();
        }).style(FlatButton.Style.DANGER));
        refresh();
    }

    private void toggleTracing() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.connection.sendCommand("battlecorrection damage");
        }
    }

    void onNewRecord() {
        refresh();
    }

    private void refresh() {
        Minecraft mc = Minecraft.getInstance();
        UUID self = mc.player != null ? mc.player.getUUID() : null;
        visible = new ArrayList<>();
        for (TraceRecord r : DamageTraceClient.records()) {
            boolean out = self != null && self.equals(r.attackerId) && !self.equals(r.victimId);
            boolean in = self != null && self.equals(r.victimId);
            if (filter == Filter.OUT && !out || filter == Filter.IN && !in) {
                continue;
            }
            visible.add(r);
        }
        if (followLatest || selected() == null) {
            selectedId = visible.isEmpty() ? -1 : visible.get(0).id;
            flowScroll = 0;
        }
        for (int i = 0; i < filterButtons.size(); i++) {
            filterButtons.get(i).style(Filter.values()[i] == filter ? FlatButton.Style.PRIMARY : FlatButton.Style.NORMAL);
        }
        clampScroll();
    }

    @Nullable
    private TraceRecord selected() {
        for (TraceRecord r : visible) {
            if (r.id == selectedId) {
                return r;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- 绘制

    @Override
    public void render(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        EditorTheme.panel(g, px, py, pw, ph);
        Font font = this.font;

        // 标题行：左边标题，右边追踪状态
        int titleY = py + 9;
        g.drawString(font, title, px + PAD_X + 2, titleY, EditorTheme.ACCENT_HI, false);
        Component status = statusLine();
        int sw = Math.min(font.width(status), pw - 2 * PAD_X - 4 - font.width(title) - 12);
        drawClipped(g, status, px + pw - PAD_X - 2 - sw, titleY, sw, EditorTheme.TEXT_MUTED);
        EditorTheme.headingLine(g, px + PAD_X, py + 20, pw - 2 * PAD_X);

        renderList(g, mouseX, mouseY);
        EditorTheme.rect(g, detailX - GAP / 2 - 1, detailY, 1, detailH, EditorTheme.DIVIDER);
        TraceRecord r = selected();
        List<Component> tooltip = null;
        if (r == null) {
            Component hint = Component.translatable(DamageTraceClient.records().isEmpty()
                    ? "battlecorrection.trace.ui.empty" : "battlecorrection.trace.ui.empty_filter");
            List<FormattedCharSequence> lines = font.split(hint, detailW - 16);
            int y = detailY + (detailH - lines.size() * 10) / 2;
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, detailX + (detailW - font.width(line)) / 2, y, EditorTheme.TEXT_MUTED, false);
                y += 10;
            }
        } else {
            tooltip = renderDetail(g, r, mouseX, mouseY);
        }
        super.render(g, mouseX, mouseY, partialTick);
        List<Component> listTip = listTooltip(mouseX, mouseY);
        if (listTip != null) {
            tooltip = listTip;
        }
        if (tooltip != null && !tooltip.isEmpty()) {
            g.renderComponentTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    @Nonnull
    private Component statusLine() {
        Component who = DamageTraceClient.watching();
        int left = DamageTraceClient.secondsLeft();
        if (who.getString().isEmpty() || left <= 0) {
            return Component.translatable("battlecorrection.trace.ui.status_off");
        }
        return Component.translatable("battlecorrection.trace.ui.status_on", who,
                String.format("%d:%02d", left / 60, left % 60));
    }

    private void renderList(@Nonnull GuiGraphics g, int mouseX, int mouseY) {
        EditorTheme.well(g, listX, listY, listW, listH, true);
        int innerY = listY + 2;
        int innerH = listH - 4;
        g.enableScissor(listX + 2, innerY, listX + listW - 2, innerY + innerH);
        UUID self = Minecraft.getInstance().player != null ? Minecraft.getInstance().player.getUUID() : null;
        int y = innerY - listScroll;
        for (TraceRecord r : visible) {
            if (y + ITEM_H >= innerY && y <= innerY + innerH) {
                boolean sel = r.id == selectedId;
                boolean hover = mouseX >= listX + 2 && mouseX < listX + listW - 2 && mouseY >= Math.max(y, innerY)
                        && mouseY < Math.min(y + ITEM_H, innerY + innerH);
                if (sel) {
                    EditorTheme.rect(g, listX + 2, y, listW - 4, ITEM_H, EditorTheme.ACCENT_SOFT);
                    EditorTheme.rect(g, listX + 2, y, 2, ITEM_H, EditorTheme.ACCENT);
                } else if (hover) {
                    EditorTheme.rect(g, listX + 2, y, listW - 4, ITEM_H, EditorTheme.BUTTON_BG);
                }
                int indent = r.parentId >= 0 ? 8 : 0;
                int tx = listX + 7 + indent;
                int tw = listW - 12 - indent;
                boolean out = self != null && self.equals(r.attackerId) && !self.equals(r.victimId);
                Component head = Component.translatable(out ? "battlecorrection.trace.chat.out" : "battlecorrection.trace.chat.in",
                        r.attacker, r.victim);
                if (r.parentId >= 0) {
                    g.drawString(font, "↳", listX + 6, y + 3, EditorTheme.TEXT_DIM, false);
                }
                drawClipped(g, head, tx, y + 3, tw, sel ? EditorTheme.TEXT : EditorTheme.TEXT_MUTED);
                Component value = r.outcome == TraceRecord.Outcome.APPLIED
                        ? Component.translatable("battlecorrection.trace.chat.value", TraceMath.fmt(dealt(r)), TraceMath.fmt(r.entry))
                        : Component.translatable("battlecorrection.trace.chat.none", TraceMath.fmt(r.entry));
                int vColor = r.outcome == TraceRecord.Outcome.APPLIED ? (out ? COLOR_UP : COLOR_CANCEL) : COLOR_INFO;
                drawClipped(g, value, tx, y + 13, tw - (r.reconciled ? 0 : font.width("⚠") + 4), vColor);
                if (!r.reconciled) {
                    g.drawString(font, "⚠", listX + listW - 4 - 2 - font.width("⚠"), y + 13, EditorTheme.WARNING, false);
                }
            }
            y += ITEM_H;
        }
        g.disableScissor();
    }

    @Nullable
    private List<Component> listTooltip(int mouseX, int mouseY) {
        TraceRecord r = listItemAt(mouseX, mouseY);
        if (r == null || r.reconciled) {
            return null;
        }
        return List.of(Component.translatable("battlecorrection.trace.ui.mismatch_short", TraceMath.fmt(r.mismatch)));
    }

    @Nullable
    private TraceRecord listItemAt(double mouseX, double mouseY) {
        if (mouseX < listX + 2 || mouseX >= listX + listW - 2 || mouseY < listY + 2 || mouseY >= listY + listH - 2) {
            return null;
        }
        int idx = (int) ((mouseY - (listY + 2) + listScroll) / ITEM_H);
        return idx >= 0 && idx < visible.size() ? visible.get(idx) : null;
    }

    /**
     * @return 鼠标下那一行的悬停提示
     */
    @Nullable
    private List<Component> renderDetail(@Nonnull GuiGraphics g, @Nonnull TraceRecord r, int mouseX, int mouseY) {
        Font font = this.font;
        int x = detailX;
        int w = detailW;
        int y = detailY + 2;
        List<Component> tooltip = null;

        // 第一行：谁打谁
        Component head = r.direct.getString().isEmpty()
                ? Component.translatable("battlecorrection.trace.ui.head", r.attacker, r.victim)
                : Component.translatable("battlecorrection.trace.ui.head_direct", r.attacker, r.direct, r.victim);
        drawClipped(g, head, x, y, w, EditorTheme.TEXT);
        y += 11;
        if (r.parentId >= 0) {
            drawClipped(g, nestedLine(r), x, y, w, EditorTheme.TEXT_MUTED);
            y += 11;
        }
        // 第二行：伤害类型、由谁发起、武器
        Component meta = r.weapon.getString().isEmpty()
                ? Component.translatable("battlecorrection.trace.ui.meta", r.damageType, r.initiator)
                : Component.translatable("battlecorrection.trace.ui.meta_weapon", r.damageType, r.initiator, r.weapon);
        // 伤害类型、发起者、武器连起来常常一行放不下，最多折成两行
        List<FormattedCharSequence> metaLines = font.split(meta, w);
        int metaH = Math.min(2, metaLines.size()) * 10;
        if (metaLines.size() <= 2) {
            for (int i = 0; i < metaLines.size(); i++) {
                g.drawString(font, metaLines.get(i), x, y + i * 10, EditorTheme.TEXT_MUTED, false);
            }
        } else {
            g.drawString(font, metaLines.get(0), x, y, EditorTheme.TEXT_MUTED, false);
            drawClipped(g, Component.literal(meta.getString().substring(
                    font.substrByWidth(meta, w).getString().length())), x, y + 10, w, EditorTheme.TEXT_MUTED);
        }
        if (mouseY >= y && mouseY < y + metaH && mouseX >= x && mouseX < x + w) {
            tooltip = new ArrayList<>(r.initiatorHover);
        }
        y += metaH + 1;
        // 第三行：结果和对账
        drawClipped(g, r.outcomeText, x, y, w, r.outcome == TraceRecord.Outcome.APPLIED ? EditorTheme.TEXT : EditorTheme.TEXT_MUTED);
        y += 11;
        Component recon = r.reconciled
                ? (killed(r) ? Component.translatable("battlecorrection.trace.ui.reconciled_kill", TraceMath.fmt(r.finalValue),
                TraceMath.fmt(r.healthLoss + r.absorbed))
                : Component.translatable("battlecorrection.trace.ui.reconciled", TraceMath.fmt(r.finalValue)))
                : Component.translatable("battlecorrection.trace.ui.mismatch", TraceMath.fmt(r.finalValue),
                TraceMath.fmt(r.healthLoss), TraceMath.fmt(r.mismatch));
        drawClipped(g, recon, x, y, w, r.reconciled ? EditorTheme.SUCCESS : EditorTheme.WARNING);
        y += 13;

        // 流水
        flowY = y;
        int legendH = 12;
        flowH = detailY + detailH - legendH - 2 - flowY;
        EditorTheme.well(g, x, flowY, w, flowH, true);
        float max = 1F;
        for (TraceStep s : r.steps) {
            max = Math.max(max, Math.max(Math.abs(s.before()), Math.abs(s.after())));
        }
        int innerX = x + 2;
        int innerW = w - 4;
        int innerY = flowY + 2;
        int innerH = flowH - 4;
        g.enableScissor(innerX, innerY, innerX + innerW, innerY + innerH);
        int rowY = innerY - flowScroll;
        int valueW = font.width("00000.00") + 4;
        boolean narrow = innerW < font.width("+0000.00 (+000%)") + valueW + 120;
        int seqW = font.width(String.valueOf(Math.max(10, r.steps.size())));
        for (int i = 0; i < r.steps.size(); i++) {
            TraceStep s = r.steps.get(i);
            if (startsGroup(r, i)) {
                if (rowY + GROUP_H >= innerY && rowY <= innerY + innerH) {
                    renderGroupHeader(g, s.phase(), innerX, rowY, innerW);
                }
                rowY += GROUP_H;
            }
            if (rowY + ROW_H >= innerY && rowY <= innerY + innerH) {
                int color = colorOf(s);
                boolean hover = mouseX >= innerX && mouseX < innerX + innerW && mouseY >= Math.max(rowY, innerY)
                        && mouseY < Math.min(rowY + ROW_H, innerY + innerH);
                if (hover) {
                    EditorTheme.rect(g, innerX, rowY, innerW, ROW_H, EditorTheme.BUTTON_BG);
                    tooltip = rowTooltip(s);
                } else if (i % 2 == 1) {
                    EditorTheme.rect(g, innerX, rowY, innerW, ROW_H, 0x0CFFFFFF);
                }
                EditorTheme.rect(g, innerX, rowY + 1, 2, ROW_H - 2, color);
                // 第一行：序号、谁（左）、变化量和这一步之后的值（右对齐两列）；第二行是优先级 / 注入位置和说明
                int textY = rowY + 3;
                String seq = String.valueOf(i + 1);
                g.drawString(font, seq, innerX + 6 + seqW - font.width(seq), textY, EditorTheme.TEXT_DIM, false);
                int cx = innerX + 6 + seqW + 5;
                String delta = deltaText(s, narrow);
                int valueRight = innerX + innerW - 4;
                int deltaRight = valueRight - valueW;
                drawClipped(g, s.who(), cx, textY, deltaRight - font.width(delta) - 6 - cx, color);
                g.drawString(font, delta, deltaRight - font.width(delta), textY, color, false);
                String value = TraceMath.fmt(s.after());
                g.drawString(font, value, valueRight - font.width(value), textY, EditorTheme.TEXT, false);
                int lineRight = innerX + innerW - 4;
                int wx = cx;
                if (!s.tag().getString().isEmpty()) {
                    // 标注最多占一半，剩下的留给说明
                    int tagW = Math.min(font.width(s.tag()), (lineRight - cx) / 2);
                    drawClipped(g, s.tag(), cx, textY + 10, tagW, EditorTheme.ACCENT);
                    wx = cx + tagW + 6;
                }
                drawClipped(g, s.what(), wx, textY + 10, lineRight - wx, EditorTheme.TEXT);
                // 横条：灰色是这一步之前，彩色是变化的那一段
                int barX = cx;
                int barW = lineRight - cx;
                int barY = rowY + ROW_H - 6;
                EditorTheme.rect(g, barX, barY, barW, 3, EditorTheme.GROOVE);
                int b = barPx(s.before(), max, barW);
                int a = barPx(s.after(), max, barW);
                EditorTheme.rect(g, barX, barY, Math.min(a, b), 3, EditorTheme.alpha(EditorTheme.TEXT_DIM, 0.8F));
                if (a != b) {
                    EditorTheme.rect(g, barX + Math.min(a, b), barY, Math.abs(a - b), 3, color);
                }
            }
            rowY += ROW_H;
        }
        g.disableScissor();
        renderLegend(g, x, detailY + detailH - legendH + 2, w);
        return tooltip;
    }

    /**
     * 阶段和上一行不同就另起一组，组头写事件名 / 方法名
     */
    private static boolean startsGroup(@Nonnull TraceRecord r, int i) {
        String phase = r.steps.get(i).phase().getString();
        return !phase.isEmpty() && (i == 0 || !phase.equals(r.steps.get(i - 1).phase().getString()));
    }

    private void renderGroupHeader(@Nonnull GuiGraphics g, @Nonnull Component phase, int x, int y, int w) {
        int tx = x + 6;
        int right = x + w - 4;
        int textW = Math.min(font.width(phase), right - tx);
        drawClipped(g, phase, tx, y + 3, textW, EditorTheme.ACCENT_HI);
        int lineX = tx + textW + 4;
        if (lineX < right) {
            EditorTheme.rect(g, lineX, y + 6, right - lineX, 1, EditorTheme.DIVIDER);
        }
    }

    private static int flowContentHeight(@Nonnull TraceRecord r) {
        int h = 0;
        for (int i = 0; i < r.steps.size(); i++) {
            h += ROW_H + (startsGroup(r, i) ? GROUP_H : 0);
        }
        return h;
    }

    /**
     * 嵌套的一击：在父记录里找到标着「这里另起一次伤害」的那一行
     */
    @Nonnull
    private static Component nestedLine(@Nonnull TraceRecord r) {
        for (TraceRecord p : DamageTraceClient.records()) {
            if (p.id != r.parentId) {
                continue;
            }
            for (int i = 0; i < p.steps.size(); i++) {
                if (p.steps.get(i).order() == r.parentOrder) {
                    return Component.translatable("battlecorrection.trace.ui.nested", i + 1);
                }
            }
        }
        return Component.translatable("battlecorrection.trace.ui.nested_unknown");
    }

    private static int barPx(float v, float max, int width) {
        return Math.max(0, Math.min(width, Math.round(Math.abs(v) / max * width)));
    }

    @Nonnull
    private static String deltaText(@Nonnull TraceStep s, boolean narrow) {
        float d = s.delta();
        if (d == 0F) {
            return s.kind() == TraceStep.Kind.INFO ? "" : "±0";
        }
        String abs = TraceMath.signed(d);
        if (narrow || s.before() == 0F || s.after() == 0F) {
            return abs;
        }
        float pct = (s.after() / s.before() - 1F) * 100F;
        if (Math.abs(pct) >= 1000F) {
            return abs;
        }
        return abs + " (" + TraceMath.signed(Math.round(pct)) + "%)";
    }

    private void renderLegend(@Nonnull GuiGraphics g, int x, int y, int w) {
        int[] colors = {COLOR_ATTACKER, COLOR_VANILLA, COLOR_UP, COLOR_DOWN, COLOR_UNKNOWN, COLOR_CANCEL};
        String[] keys = {"attacker", "vanilla", "up", "down", "unknown", "cancel"};
        int cx = x;
        for (int i = 0; i < colors.length; i++) {
            Component label = Component.translatable("battlecorrection.trace.ui.legend." + keys[i]);
            int need = 8 + font.width(label) + 10;
            if (cx + need > x + w) {
                break;
            }
            EditorTheme.rect(g, cx, y + 1, 6, 6, colors[i]);
            g.drawString(font, label, cx + 9, y, EditorTheme.TEXT_DIM, false);
            cx += need;
        }
    }

    /**
     * 击杀那一击目标剩的血比伤害少，实际只扣得掉剩下的那些
     */
    static boolean killed(@Nonnull TraceRecord r) {
        return r.victimHealthAfter <= 0F && r.finalValue > r.healthLoss + r.absorbed + 0.01F;
    }

    static float dealt(@Nonnull TraceRecord r) {
        return r.reconciled && killed(r) ? r.finalValue : r.healthLoss + r.absorbed;
    }

    static int colorOf(@Nonnull TraceStep s) {
        return switch (s.kind()) {
            case ATTACKER -> COLOR_ATTACKER;
            case VANILLA -> COLOR_VANILLA;
            case INFO -> COLOR_INFO;
            case CANCEL -> COLOR_CANCEL;
            case UNKNOWN -> COLOR_UNKNOWN;
            case MOD -> s.delta() > 0F ? COLOR_UP : (s.delta() < 0F ? COLOR_DOWN : EditorTheme.TEXT);
        };
    }

    @Nonnull
    private static List<Component> rowTooltip(@Nonnull TraceStep s) {
        List<Component> lines = new ArrayList<>();
        lines.add(s.what());
        lines.add(Component.translatable("battlecorrection.trace.ui.row_who", s.who()));
        if (!s.phase().getString().isEmpty()) {
            lines.add(s.tag().getString().isEmpty() ? s.phase()
                    : Component.empty().append(s.phase()).append(" · ").append(s.tag()));
        }
        lines.add(Component.translatable("battlecorrection.trace.ui.row_values", TraceMath.fmt(s.before()), TraceMath.fmt(s.after())));
        if (!s.hover().isEmpty()) {
            lines.add(CommonComponents.EMPTY);
            lines.addAll(s.hover());
        }
        return lines;
    }

    private void drawClipped(@Nonnull GuiGraphics g, @Nonnull Component c, int x, int y, int maxW, int color) {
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

    // ---------------------------------------------------------------- 输入

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        TraceRecord r = listItemAt(mouseX, mouseY);
        if (r != null && button == 0) {
            selectedId = r.id;
            followLatest = r == (visible.isEmpty() ? null : visible.get(0));
            flowScroll = 0;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int step = (int) (-delta * ROW_H);
        if (mouseX >= listX && mouseX < listX + listW && mouseY >= listY && mouseY < listY + listH) {
            listScroll += step;
        } else if (mouseX >= detailX && mouseX < detailX + detailW && mouseY >= flowY && mouseY < flowY + flowH) {
            flowScroll += step;
        } else {
            return super.mouseScrolled(mouseX, mouseY, delta);
        }
        clampScroll();
        return true;
    }

    private void clampScroll() {
        int listMax = Math.max(0, visible.size() * ITEM_H - (listH - 4));
        listScroll = Math.max(0, Math.min(listScroll, listMax));
        TraceRecord r = selected();
        int flowMax = Math.max(0, (r == null ? 0 : flowContentHeight(r)) - (flowH - 4));
        flowScroll = Math.max(0, Math.min(flowScroll, flowMax));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (DamageTraceClient.KEY_OPEN.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
