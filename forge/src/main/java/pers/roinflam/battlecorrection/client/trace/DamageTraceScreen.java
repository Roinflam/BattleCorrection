package pers.roinflam.battlecorrection.client.trace;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import pers.roinflam.battlecorrection.client.editor.EditorTheme;
import pers.roinflam.battlecorrection.client.editor.widget.FlatButton;
import pers.roinflam.battlecorrection.config.ConfigTraceHud;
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
    private boolean detail = ConfigTraceHud.DETAIL_VIEW.get();
    @Nullable
    private FlatButton viewButton;
    @Nullable
    private FlatButton scopeButton;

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
        Component simpleLabel = Component.translatable("battlecorrection.trace.ui.view.simple");
        Component detailLabel = Component.translatable("battlecorrection.trace.ui.view.detail");
        int vw = Math.max(font.width(simpleLabel), font.width(detailLabel)) + 16;
        viewButton = new FlatButton(detailX + detailW - vw, detailY, vw, BUTTON_H, detail ? detailLabel : simpleLabel, () -> {
            detail = !detail;
            ConfigTraceHud.DETAIL_VIEW.set(detail);
            ConfigTraceHud.DETAIL_VIEW.save();
            rebuildWidgets();
        }).tooltip(Component.translatable("battlecorrection.trace.ui.view_hover"));
        addRenderableWidget(viewButton);
        Component currentLabel = Component.translatable("battlecorrection.trace.ui.scope.current");
        Component historyLabel = Component.translatable("battlecorrection.trace.ui.scope.history");
        int cw = Math.max(font.width(currentLabel), font.width(historyLabel)) + 16;
        boolean currentOnly = ConfigTraceHud.CURRENT_ATTACK_ONLY.get();
        scopeButton = new FlatButton(viewButton.getX() - 2 - cw, detailY, cw, BUTTON_H, currentOnly ? currentLabel : historyLabel, () -> {
            ConfigTraceHud.CURRENT_ATTACK_ONLY.set(!ConfigTraceHud.CURRENT_ATTACK_ONLY.get());
            ConfigTraceHud.CURRENT_ATTACK_ONLY.save();
            followLatest = true;
            listScroll = 0;
            rebuildWidgets();
        }).tooltip(Component.translatable("battlecorrection.trace.ui.scope_hover"));
        addRenderableWidget(scopeButton);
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
        for (TraceRecord r : DamageTraceClient.view()) {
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
                int indent = indentOf(r);
                int tx = listX + 7 + indent;
                int tw = listW - 12 - indent;
                boolean out = self != null && self.equals(r.attackerId) && !self.equals(r.victimId);
                Component head = Component.translatable(out ? "battlecorrection.trace.chat.out" : "battlecorrection.trace.chat.in",
                        r.attacker, r.victim);
                if (r.depth > 0 || r.parentId >= 0) {
                    // 每层一条竖线，层级多时一眼能看出谁挂在谁下面
                    for (int d = 1; d * INDENT < indent; d++) {
                        EditorTheme.rect(g, listX + 8 + (d - 1) * INDENT, y, 1, ITEM_H, EditorTheme.DIVIDER);
                    }
                    g.drawString(font, "↳", tx - 8, y + 3, EditorTheme.TEXT_DIM, false);
                }
                drawClipped(g, head, tx, y + 3, tw, sel ? EditorTheme.TEXT : EditorTheme.TEXT_MUTED);
                Component value = r.outcome == TraceRecord.Outcome.APPLIED
                        ? Component.translatable("battlecorrection.trace.chat.value", TraceMath.fmt(dealt(r)), TraceMath.fmt(summarize(r).dealt))
                        : Component.translatable("battlecorrection.trace.chat.none", TraceMath.fmt(summarize(r).dealt));
                int from = stepInParent(r);
                if (from > 0) {
                    value = Component.translatable("battlecorrection.trace.ui.list_nested", from).append(" · ").append(value);
                }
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
        if (r == null || r.reconciled && r.depth == 0 && r.parentId < 0) {
            return null;
        }
        List<Component> lines = new ArrayList<>();
        if (r.depth > 0 || r.parentId >= 0) {
            lines.add(nestedLine(r));
        }
        if (!r.reconciled) {
            lines.add(Component.translatable("battlecorrection.trace.ui.mismatch_short", TraceMath.fmt(r.mismatch)));
        }
        return lines;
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
        List<Component> tooltip = null;

        // 第一行：谁打谁，和右上角的视图切换按钮同高居中
        Component head = r.direct.getString().isEmpty()
                ? Component.translatable("battlecorrection.trace.ui.head", r.attacker, r.victim)
                : Component.translatable("battlecorrection.trace.ui.head_direct", r.attacker, r.direct, r.victim);
        FlatButton leftmost = scopeButton != null ? scopeButton : viewButton;
        int headW = leftmost != null ? leftmost.getX() - 6 - x : w;
        drawClipped(g, head, x, detailY + (BUTTON_H - 8) / 2, headW, EditorTheme.TEXT);
        int y = detailY + BUTTON_H + 3;
        if (r.parentId >= 0) {
            drawClipped(g, nestedLine(r), x, y, w, EditorTheme.TEXT_MUTED);
            y += 11;
        }
        Component src = Component.translatable("battlecorrection.trace.ui.source",
                r.source.getString().isEmpty() ? r.initiator : r.source);
        drawClipped(g, src, x, y, w, EditorTheme.TEXT_MUTED);
        y += 11;
        if (detail) {
            Component meta = r.weapon.getString().isEmpty()
                    ? Component.translatable("battlecorrection.trace.ui.meta", r.damageType, r.initiator)
                    : Component.translatable("battlecorrection.trace.ui.meta_weapon", r.damageType, r.initiator, r.weapon);
            drawClipped(g, meta, x, y, w, EditorTheme.TEXT_DIM);
            if (mouseY >= y && mouseY < y + 10 && mouseX >= x && mouseX < x + w) {
                tooltip = new ArrayList<>(r.initiatorHover);
            }
            y += 11;
        }

        // 结论带：打出 → 加 → 减 → 实际掉血，下面一行是加得最多 / 减得最多（没扣血时写原因）
        int bandH = 26;
        EditorTheme.well(g, x, y, w, bandH, false);
        Summary sum = summarize(r);
        List<Component> parts = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        parts.add(Component.translatable("battlecorrection.trace.ui.band.dealt", TraceMath.fmt(sum.dealt)));
        colors.add(COLOR_ATTACKER);
        parts.add(Component.translatable("battlecorrection.trace.ui.band.up", TraceMath.fmt(sum.up)));
        colors.add(sum.up > 0F ? COLOR_UP : EditorTheme.TEXT_DIM);
        parts.add(Component.translatable("battlecorrection.trace.ui.band.down", TraceMath.fmt(-sum.down)));
        colors.add(sum.down < 0F ? COLOR_DOWN : EditorTheme.TEXT_DIM);
        float lost = r.outcome == TraceRecord.Outcome.APPLIED ? dealt(r) : r.healthLoss + r.absorbed;
        parts.add(Component.translatable(r.dummy ? "battlecorrection.trace.ui.band.final_dummy" : "battlecorrection.trace.ui.band.final", TraceMath.fmt(lost)));
        colors.add(EditorTheme.ACCENT_HI);
        String arrow = " → ";
        String mark = r.reconciled ? " ✔" : "";
        Component mismatch = r.reconciled ? Component.empty()
                : Component.translatable("battlecorrection.trace.ui.band.mismatch", TraceMath.fmt(r.mismatch));
        int bx = x + 6;
        int bRight = x + w - 6;
        int by = y + 4;
        // 对勾 / 差额先留好位置，数字再长也只截前面的部分
        Component tail = r.reconciled ? Component.literal(mark) : Component.literal("  ").append(mismatch);
        int tailW = Math.min(font.width(tail), (bRight - bx) / 3);
        int partsRight = bRight - tailW;
        for (int i = 0; i < parts.size() && bx < partsRight; i++) {
            if (i > 0) {
                int aw = Math.min(font.width(arrow), partsRight - bx);
                drawClipped(g, Component.literal(arrow), bx, by, aw, EditorTheme.TEXT_DIM);
                bx += aw;
            }
            int pw = Math.min(font.width(parts.get(i)), partsRight - bx);
            drawClipped(g, parts.get(i), bx, by, pw, colors.get(i));
            bx += pw;
        }
        drawClipped(g, tail, bx, by, tailW, r.reconciled ? EditorTheme.SUCCESS : EditorTheme.WARNING);
        Component line2;
        int line2Color = EditorTheme.TEXT_MUTED;
        if (r.outcome != TraceRecord.Outcome.APPLIED) {
            line2 = r.outcomeText;
        } else if (sum.mostUp == null && sum.mostDown == null) {
            line2 = Component.translatable("battlecorrection.trace.ui.band.no_change");
        } else {
            MutableComponent l = Component.empty();
            if (sum.mostUp != null) {
                l.append(Component.translatable("battlecorrection.trace.ui.band.most_up", subject(sum.mostUp),
                        TraceMath.signed(sum.mostUp.delta())));
            }
            if (sum.mostDown != null) {
                if (sum.mostUp != null) {
                    l.append(Component.translatable("battlecorrection.trace.ui.band.sep"));
                }
                l.append(Component.translatable("battlecorrection.trace.ui.band.most_down", subject(sum.mostDown),
                        TraceMath.fmt(sum.mostDown.delta())));
            }
            line2 = l;
        }
        drawClipped(g, line2, x + 6, y + 15, w - 12, line2Color);
        if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + bandH) {
            tooltip = bandTooltip(r);
        }
        y += bandH + 4;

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
        int seqW = font.width(String.valueOf(Math.max(10, r.steps.size())));
        for (int i = 0; i < r.steps.size(); i++) {
            TraceStep s = r.steps.get(i);
            if (startsGroup(r, i)) {
                if (rowY + GROUP_H >= innerY && rowY <= innerY + innerH) {
                    renderGroupHeader(g, phaseTitle(s.phase()), innerX, rowY, innerW);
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
                // 第一行：序号、主语、所属模组（小标签），右边是增减量和这一步之后的值；第二行是事件标签和一句说明
                int textY = rowY + 3;
                String seq = String.valueOf(i + 1);
                g.drawString(font, seq, innerX + 6 + seqW - font.width(seq), textY, EditorTheme.TEXT_DIM, false);
                int cx = innerX + 6 + seqW + 5;
                String delta = deltaText(s);
                int valueRight = innerX + innerW - 4;
                int deltaRight = valueRight - valueW;
                int whoRight = deltaRight - font.width(delta) - 6;
                Component modTag = s.mod();
                int modW = modTag.getString().isEmpty() ? 0 : Math.min(font.width(modTag) + 8, (whoRight - cx) / 2);
                int whoW = Math.min(font.width(s.who()), whoRight - cx - modW);
                drawClipped(g, s.who(), cx, textY, whoW, color);
                if (modW > 0) {
                    int tx = cx + whoW + 4;
                    EditorTheme.rect(g, tx, textY - 1, modW - 4, 10, 0x22FFFFFF);
                    drawClipped(g, modTag, tx + 2, textY, modW - 8, EditorTheme.TEXT_MUTED);
                }
                g.drawString(font, delta, deltaRight - font.width(delta), textY, color, false);
                String value = TraceMath.fmt(s.after());
                g.drawString(font, value, valueRight - font.width(value), textY, EditorTheme.TEXT, false);
                int lineRight = innerX + innerW - 4;
                int wx = cx;
                Component tag = tagText(s);
                if (!tag.getString().isEmpty()) {
                    // 标签最多占一半，剩下的留给说明
                    int tagW = Math.min(font.width(tag), (lineRight - cx) / 2);
                    drawClipped(g, tag, cx, textY + 10, tagW, EditorTheme.ACCENT);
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

    @Nonnull
    private List<Component> bandTooltip(@Nonnull TraceRecord r) {
        List<Component> lines = new ArrayList<>();
        lines.add(r.outcomeText);
        lines.add(r.reconciled
                ? (killed(r) ? Component.translatable("battlecorrection.trace.ui.reconciled_kill", TraceMath.fmt(r.finalValue),
                TraceMath.fmt(r.healthLoss + r.absorbed))
                : Component.translatable(r.dummy ? "battlecorrection.trace.ui.reconciled_dummy" : "battlecorrection.trace.ui.reconciled", TraceMath.fmt(r.finalValue)))
                : Component.translatable("battlecorrection.trace.ui.mismatch", TraceMath.fmt(r.finalValue),
                TraceMath.fmt(r.healthLoss), TraceMath.fmt(r.mismatch)));
        return lines;
    }

    /**
     * 结论带的数：打出的值是「这一击打出多少」那几行算完的值，之后每一行的增减分别累加
     */
    record Summary(float dealt, float up, float down, @Nullable TraceStep mostUp, @Nullable TraceStep mostDown) {
    }

    @Nonnull
    static Summary summarize(@Nonnull TraceRecord r) {
        int start = afterAttack(r);
        float dealt = start > 0 ? r.steps.get(start - 1).after() : r.entry;
        float up = 0F;
        float down = 0F;
        TraceStep mostUp = null;
        TraceStep mostDown = null;
        for (int i = start; i < r.steps.size(); i++) {
            TraceStep s = r.steps.get(i);
            float d = s.delta();
            if (d > 0F) {
                up += d;
                if (s.kind() != TraceStep.Kind.INFO && (mostUp == null || d > mostUp.delta())) {
                    mostUp = s;
                }
            } else if (d < 0F) {
                down += d;
                if (s.kind() != TraceStep.Kind.INFO && (mostDown == null || d < mostDown.delta())) {
                    mostDown = s;
                }
            }
        }
        return new Summary(dealt, up, down, mostUp, mostDown);
    }

    /**
     * 「这一击打出多少」那几行之后的第一行
     */
    static int afterAttack(@Nonnull TraceRecord r) {
        int start = 0;
        for (int i = 0; i < r.steps.size(); i++) {
            if (isAttackPhase(r.steps.get(i).phase())) {
                start = i + 1;
            }
        }
        return start;
    }

    private static boolean isAttackPhase(@Nonnull Component phase) {
        if (phase.getContents() instanceof TranslatableContents tc) {
            String k = tc.getKey();
            return k.endsWith(".phase.source") || k.endsWith(".phase.player_attack") || k.endsWith(".phase.mob_attack")
                    || k.endsWith(".phase.crit_event") || k.endsWith(".phase.slashblade") || k.endsWith(".phase.gun")
                    || k.endsWith(".phase.spell");
        }
        return false;
    }

    /**
     * 主语带上所属模组：「锋利 V（某模组）」，面板和结论带用
     */
    @Nonnull
    static Component subject(@Nonnull TraceStep s) {
        if (s.mod().getString().isEmpty()) {
            return s.who();
        }
        return Component.translatable("battlecorrection.trace.ui.subject_mod", s.who(), s.mod());
    }

    /**
     * 组头：简明视图用玩家看得懂的说法，详细视图用带事件 / 方法原名的说法
     */
    @Nonnull
    private Component phaseTitle(@Nonnull Component phase) {
        if (!detail && phase.getContents() instanceof TranslatableContents tc) {
            return Component.translatable(tc.getKey() + ".simple");
        }
        return phase;
    }

    /**
     * 第二行开头的标签（事件优先级、mixin 位置）只在详细视图里显示
     */
    @Nonnull
    private Component tagText(@Nonnull TraceStep s) {
        return detail ? s.tag() : Component.empty();
    }

    /**
     * 阶段和上一行不同就另起一组；简明视图里几个阶段可能是同一个说法，按显示出来的文字比
     */
    private boolean startsGroup(@Nonnull TraceRecord r, int i) {
        String phase = phaseTitle(r.steps.get(i).phase()).getString();
        return !r.steps.get(i).phase().getString().isEmpty()
                && (i == 0 || !phase.equals(phaseTitle(r.steps.get(i - 1).phase()).getString()));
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

    private int flowContentHeight(@Nonnull TraceRecord r) {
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
        int level = Math.max(1, r.depth);
        int from = stepInParent(r);
        return from > 0 ? Component.translatable("battlecorrection.trace.ui.nested", level, from)
                : Component.translatable("battlecorrection.trace.ui.nested_unknown", level);
    }

    /**
     * 引出这条连锁伤害的是父记录里的第几行（从 1 数），父记录不在了返回 -1
     */
    static int stepInParent(@Nonnull TraceRecord r) {
        if (r.parentId < 0) {
            return -1;
        }
        TraceRecord p = DamageTraceClient.byId(r.parentId);
        if (p == null) {
            return -1;
        }
        for (int i = 0; i < p.steps.size(); i++) {
            if (p.steps.get(i).order() == r.parentOrder) {
                return i + 1;
            }
        }
        return -1;
    }

    static final int INDENT = 8;

    /**
     * 缩进按层数走，四层封顶，免得窄列表里只剩缩进
     */
    static int indentOf(@Nonnull TraceRecord r) {
        int depth = r.depth > 0 ? r.depth : (r.parentId >= 0 ? 1 : 0);
        return Math.min(depth, 4) * INDENT;
    }

    private static int barPx(float v, float max, int width) {
        return Math.max(0, Math.min(width, Math.round(Math.abs(v) / max * width)));
    }

    /**
     * 增减量一律写差值；乘了多少倍写在说明里
     */
    @Nonnull
    private static String deltaText(@Nonnull TraceStep s) {
        float d = s.delta();
        if (d == 0F) {
            return s.kind() == TraceStep.Kind.INFO ? "" : "±0";
        }
        return TraceMath.signed(d);
    }

    private void renderLegend(@Nonnull GuiGraphics g, int x, int y, int w) {
        int[] colors = {COLOR_ATTACKER, COLOR_UP, COLOR_DOWN, COLOR_UNKNOWN, COLOR_CANCEL};
        String[] keys = {"base", "up", "down", "unknown", "cancel"};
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
            case INFO -> COLOR_INFO;
            case CANCEL -> COLOR_CANCEL;
            case UNKNOWN -> COLOR_UNKNOWN;
            case MOD, VANILLA -> s.delta() > 0F ? COLOR_UP : (s.delta() < 0F ? COLOR_DOWN : EditorTheme.TEXT);
        };
    }

    @Nonnull
    private List<Component> rowTooltip(@Nonnull TraceStep s) {
        List<Component> lines = new ArrayList<>();
        lines.add(s.who());
        lines.add(s.what());
        if (!s.mod().getString().isEmpty()) {
            lines.add(Component.translatable("battlecorrection.trace.ui.row_who", s.mod()));
        }
        if (detail && !s.phase().getString().isEmpty()) {
            lines.add(s.tag().getString().isEmpty() ? s.phase()
                    : Component.empty().append(s.phase()).append(" · ").append(s.tag()));
        }
        lines.add(Component.translatable("battlecorrection.trace.ui.row_values", TraceMath.fmt(s.before()), TraceMath.fmt(s.after())));
        List<Component> extra = new ArrayList<>();
        for (Component h : s.hover()) {
            // 代码位置只对查问题的人有用
            if (detail || !(h.getContents() instanceof TranslatableContents tc && tc.getKey().endsWith(".hover.called_from"))) {
                extra.add(h);
            }
        }
        if (!extra.isEmpty()) {
            lines.add(CommonComponents.EMPTY);
            lines.addAll(extra);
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
