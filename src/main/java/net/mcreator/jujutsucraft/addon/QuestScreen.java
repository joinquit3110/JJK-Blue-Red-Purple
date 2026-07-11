package net.mcreator.jujutsucraft.addon;

import java.util.List;

import net.mcreator.jujutsucraft.addon.quest.QuestProgress;
import net.mcreator.jujutsucraft.addon.ui.HudVisibility;
import net.mcreator.jujutsucraft.addon.ui.QuestView;
import net.mcreator.jujutsucraft.addon.ui.ReferenceStyle;
import net.mcreator.jujutsucraft.addon.ui.UiLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * {@code Quest_UI} screen rendered with the shared {@link ReferenceStyle}.
 *
 * <p>The screen is a thin presentation layer over the pure {@link QuestView} helper: it reads the
 * already-synced {@link ClientPacketHandler.ClientMartialCache#quests} list each frame,
 * normalizes it into display {@link QuestView.Row rows} ({@link QuestView#rows(List)}), and draws one
 * row per quest with a title + description and a "current / target" progress bar whose fill is
 * {@link QuestView#progress(int, int)}. When there is no quest to show
 * ({@link QuestView#isEmpty(List)}) it draws an empty state instead of an information-less blank list
 *.</p>
 *
 * <p>The screen only opens / shows content while the {@code Quest_System} gamerule is enabled
 * ({@code HudVisibility.questUiVisible}); the open path in {@code ClientEvents} performs that check, and
 * {@link #render} re-checks every frame so a gamerule toggled off while the screen is open immediately
 * closes it. A {@code null} player results in an early return.</p>
 */
public final class QuestScreen extends Screen {

    private static final int BASE_W = 460;
    private static final int BASE_H = 340;
    private static final int MIN_W = 240;
    private static final int MIN_H = 200;

    private static final int HEADER_H = 44;
    private static final int FOOTER_H = 30;
    private static final int ROW_H = 52;
    private static final int ROW_GAP = 6;
    private static final int PAD = 14;

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    private float openAnim;
    private long openTimeMs;
    private boolean playedOpenSound;

    private boolean hoveredClose;
    private int hoveredRow = -1;
    private int lastHoveredRow = -2;
    private int scroll;

    public QuestScreen() {
        super(Component.literal("Quests"));
        this.openTimeMs = System.currentTimeMillis();
    }

    @Override
    protected void init() {
        super.init();
        this.computeLayout();
        if (!this.playedOpenSound) {
            ReferenceStyle.playOpen();
            this.playedOpenSound = true;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        long now = System.currentTimeMillis();
        this.openAnim = Math.min(1.0f, (float) (now - this.openTimeMs) / 300.0f);
    }

    /**
     * Re-checks the quest gamerule each frame so the screen closes if quests are disabled. The raw
     * gamerule boolean is routed through {@link HudVisibility#questUiVisible(boolean)} so the
     * open/visibility decision stays in the shared pure predicate (Req 5.8).
     */
    private boolean questsEnabled(Minecraft mc) {
        if (mc.level == null) {
            return false;
        }
        boolean gameruleOn = AddonGameRules.clientEnabled(mc.level, AddonGameRules.QUEST_SYSTEM_ENABLED);
        return HudVisibility.questUiVisible(gameruleOn);
    }

    private void computeLayout() {
        UiLayout.PanelRect rect = UiLayout.responsivePanel(this.width, this.height, BASE_W, BASE_H, MIN_W, MIN_H);
        this.panelX = rect.x();
        this.panelY = rect.y();
        this.panelW = rect.w();
        this.panelH = rect.h();
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        // Early return + gamerule gate: no player or quests disabled -> close, render nothing.
        if (mc.player == null || !this.questsEnabled(mc)) {
            this.onClose();
            return;
        }
        this.computeLayout();
        this.renderBackground(gfx);

        // Reference_Style panel.
        ReferenceStyle.panel(gfx, this.panelX, this.panelY, this.panelW, this.panelH, this.openAnim);

        Font font = this.font;

        // Refresh from the synced cache every frame.
        List<QuestProgress.Progress> cached = ClientPacketHandler.ClientMartialCache.quests;
        List<QuestView.Row> rows = QuestView.rows(cached);

        this.drawHeader(gfx, font, rows.size());

        int contentX = this.panelX + PAD;
        int contentY = this.panelY + HEADER_H;
        int contentW = this.panelW - PAD * 2;
        int contentBottom = this.panelY + this.panelH - FOOTER_H;
        int contentH = contentBottom - contentY;

        // Footer close button.
        int closeW = 58;
        int closeH = 20;
        int closeX = this.panelX + this.panelW - PAD - closeW;
        int closeY = this.panelY + this.panelH - FOOTER_H + (FOOTER_H - closeH) / 2;
        this.hoveredClose = isIn(mouseX, mouseY, closeX, closeY, closeW, closeH);

        if (QuestView.isEmpty(cached)) {
            // Empty state instead of an information-less blank list.
            this.drawEmptyState(gfx, font, contentX, contentY, contentW, contentH);
            this.hoveredRow = -1;
        } else {
            this.drawRows(gfx, font, rows, contentX, contentY, contentW, contentH, mouseX, mouseY);
        }

        this.drawCloseButton(gfx, font, closeX, closeY, closeW, closeH);

        // Hover description panel (Req 5.5): show the hovered quest's description in a
        // Reference_Style tooltip box anchored near the cursor.
        if (this.hoveredRow >= 0 && this.hoveredRow < rows.size()) {
            this.drawQuestTooltip(gfx, font, rows.get(this.hoveredRow), mouseX, mouseY);
        }

        // Hover sound on row transition.
        if (this.hoveredRow != this.lastHoveredRow) {
            if (this.hoveredRow >= 0) {
                ReferenceStyle.playHover(this.hoveredRow);
            }
            this.lastHoveredRow = this.hoveredRow;
        }

        super.render(gfx, mouseX, mouseY, partialTick);
    }

    private void drawHeader(GuiGraphics gfx, Font font, int questCount) {
        int alpha = (int) (this.openAnim * 255.0f);
        String title = "QUESTS";
        gfx.drawString(font, title, this.panelX + PAD, this.panelY + 14,
                ReferenceStyle.argb(alpha, ReferenceStyle.TEXT), false);

        // Stat pill: number of tracked quests.
        int pillW = 96;
        int pillH = 26;
        int pillX = this.panelX + this.panelW - PAD - pillW;
        int pillY = this.panelY + (HEADER_H - pillH) / 2 - 2;
        ReferenceStyle.pill(gfx, pillX, pillY, pillW, pillH, "TRACKED",
                Integer.toString(questCount), questCount > 0 ? ReferenceStyle.BLUE : ReferenceStyle.TEXT_DIM);
    }

    private void drawRows(GuiGraphics gfx, Font font, List<QuestView.Row> rows,
                          int x, int y, int w, int h, int mouseX, int mouseY) {
        int rowStride = ROW_H + ROW_GAP;
        int visibleRows = Math.max(1, (h + ROW_GAP) / rowStride);
        int maxScroll = Math.max(0, rows.size() - visibleRows);
        this.scroll = Math.max(0, Math.min(this.scroll, maxScroll));

        this.hoveredRow = -1;
        for (int i = 0; i < visibleRows; i++) {
            int idx = i + this.scroll;
            if (idx >= rows.size()) {
                break;
            }
            int ry = y + i * rowStride;
            boolean hover = isIn(mouseX, mouseY, x, ry, w, ROW_H);
            if (hover) {
                this.hoveredRow = idx;
            }
            this.drawRow(gfx, font, rows.get(idx), x, ry, w, hover);
        }

        // Scroll affordance when there are more quests than fit.
        if (maxScroll > 0) {
            String more = (this.scroll > 0 ? "\u25B2 " : "") + (this.scroll < maxScroll ? "\u25BC scroll" : "");
            if (!more.isBlank()) {
                gfx.drawString(font, more.trim(), x, y + h - font.lineHeight + 2,
                        ReferenceStyle.argb(160, ReferenceStyle.TEXT_DIM), false);
            }
        }
    }

    private void drawRow(GuiGraphics gfx, Font font, QuestView.Row row, int x, int y, int w, boolean hover) {
        int bg = hover ? ReferenceStyle.ROW_HOVER : ReferenceStyle.ROW;
        gfx.fill(x, y, x + w, y + ROW_H, ReferenceStyle.argb(235, bg));

        int accent = stateColor(row.state());
        // Left accent strip keyed to quest state.
        gfx.fill(x, y, x + 3, y + ROW_H, ReferenceStyle.argb(255, accent));

        // Per-quest state icon (Req 1.3 / 5.3): a small accent-bordered glyph box.
        int iconSize = 16;
        int iconX = x + 9;
        int iconY = y + (ROW_H - iconSize) / 2;
        this.drawQuestIcon(gfx, font, row.state(), iconX, iconY, iconSize, accent);

        int textX = iconX + iconSize + 8;
        int textW = x + w - 10 - textX;
        // Title.
        gfx.drawString(font, ReferenceStyle.fit(font, row.title(), textW), textX, y + 6,
                ReferenceStyle.argb(255, ReferenceStyle.TEXT), false);
        // Description.
        gfx.drawString(font, ReferenceStyle.fit(font, row.description(), textW), textX, y + 6 + font.lineHeight + 2,
                ReferenceStyle.argb(255, ReferenceStyle.TEXT_MID), false);

        // Progress bar + "current / target" + %.
        int barX = textX;
        int barY = y + ROW_H - 14;
        int barW = textW;
        int barH = 6;
        float pct = QuestView.progress(row.current(), row.target());
        gfx.fill(barX, barY, barX + barW, barY + barH, ReferenceStyle.argb(255, 0x10202F));
        int fillW = Math.max(0, Math.min(barW, Math.round(barW * pct)));
        if (fillW > 0) {
            gfx.fill(barX, barY, barX + fillW, barY + barH, ReferenceStyle.argb(255, accent));
        }

        String progText = row.current() + " / " + row.target() + "  (" + Math.round(pct * 100.0f) + "%)";
        int progW = font.width(progText);
        gfx.drawString(font, progText, x + w - 10 - progW, barY - font.lineHeight - 1,
                ReferenceStyle.argb(255, ReferenceStyle.TEXT_MID), false);
    }

    /** Draws a small accent-bordered icon box with a state glyph for one quest row. */
    private void drawQuestIcon(GuiGraphics gfx, Font font, QuestProgress.State state,
                               int x, int y, int size, int accent) {
        gfx.fill(x, y, x + size, y + size, ReferenceStyle.argb(235, 0x0B1626));
        gfx.fill(x, y, x + size, y + 1, ReferenceStyle.argb(170, accent));
        gfx.fill(x, y + size - 1, x + size, y + size, ReferenceStyle.argb(120, accent));
        gfx.fill(x, y, x + 1, y + size, ReferenceStyle.argb(170, accent));
        gfx.fill(x + size - 1, y, x + size, y + size, ReferenceStyle.argb(120, accent));
        String glyph = stateGlyph(state);
        gfx.drawString(font, glyph, x + (size - font.width(glyph)) / 2, y + (size - font.lineHeight) / 2 + 1,
                ReferenceStyle.argb(255, accent), false);
    }

    /** Reference_Style hover description panel for the hovered quest (Req 5.5). */
    private void drawQuestTooltip(GuiGraphics gfx, Font font, QuestView.Row row, int mouseX, int mouseY) {
        String title = row.title();
        String desc = row.description();
        String prog = "Progress: " + row.current() + " / " + row.target();
        int maxW = Math.max(font.width(title), Math.max(font.width(desc), font.width(prog)));
        int tw = Math.min(Math.max(40, this.width - 8), maxW + 18);
        int th = 9 + font.lineHeight * 3 + 12;
        int tx = Math.min(mouseX + 14, this.width - tw - 4);
        int ty = Math.min(Math.max(4, mouseY - th - 4), Math.max(4, this.height - th - 4));

        int accent = stateColor(row.state());
        ReferenceStyle.fillVerticalGradient(gfx, tx, ty, tx + tw, ty + th,
                ReferenceStyle.argb(244, ReferenceStyle.PANEL_TOP), ReferenceStyle.argb(244, ReferenceStyle.PANEL_BOTTOM));
        gfx.fill(tx, ty, tx + tw, ty + 1, ReferenceStyle.argb(170, accent));
        gfx.fill(tx, ty + th - 1, tx + tw, ty + th, ReferenceStyle.argb(150, ReferenceStyle.RED));
        gfx.fill(tx, ty, tx + 1, ty + th, ReferenceStyle.argb(150, ReferenceStyle.BLUE));
        gfx.fill(tx + tw - 1, ty, tx + tw, ty + th, ReferenceStyle.argb(130, ReferenceStyle.RED));

        int innerW = tw - 14;
        int lineX = tx + 8;
        int lineY = ty + 7;
        gfx.drawString(font, ReferenceStyle.fit(font, title, innerW), lineX, lineY,
                ReferenceStyle.argb(255, accent), false);
        gfx.drawString(font, ReferenceStyle.fit(font, desc, innerW), lineX, lineY + font.lineHeight + 1,
                ReferenceStyle.argb(255, ReferenceStyle.TEXT_MID), false);
        gfx.drawString(font, ReferenceStyle.fit(font, prog, innerW), lineX, lineY + (font.lineHeight + 1) * 2,
                ReferenceStyle.argb(255, ReferenceStyle.TEXT_DIM), false);
    }

    private void drawEmptyState(GuiGraphics gfx, Font font, int x, int y, int w, int h) {
        String line1 = "No quests yet";
        String line2 = "Complete martial actions to unlock quests.";
        int cx = x + w / 2;
        int cy = y + h / 2;
        gfx.drawCenteredString(font, line1, cx, cy - font.lineHeight,
                ReferenceStyle.argb(255, ReferenceStyle.TEXT_MID));
        gfx.drawCenteredString(font, ReferenceStyle.fit(font, line2, w - 8), cx, cy + 2,
                ReferenceStyle.argb(255, ReferenceStyle.TEXT_DIM));
    }

    private void drawCloseButton(GuiGraphics gfx, Font font, int x, int y, int w, int h) {
        int bg = this.hoveredClose ? 0x33446A : 0x1B2A3F;
        gfx.fill(x, y, x + w, y + h, ReferenceStyle.argb(245, bg));
        gfx.fill(x, y, x + w, y + 1, ReferenceStyle.argb(150, ReferenceStyle.BLUE));
        gfx.fill(x, y + h - 1, x + w, y + h, ReferenceStyle.argb(150, ReferenceStyle.RED));
        String label = "CLOSE";
        gfx.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - font.lineHeight) / 2 + 1,
                ReferenceStyle.argb(255, ReferenceStyle.TEXT), false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        this.computeLayout();
        int closeW = 58;
        int closeH = 20;
        int closeX = this.panelX + this.panelW - PAD - closeW;
        int closeY = this.panelY + this.panelH - FOOTER_H + (FOOTER_H - closeH) / 2;
        if (isIn((int) mouseX, (int) mouseY, closeX, closeY, closeW, closeH)) {
            ReferenceStyle.playSelect();
            this.onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta > 0) {
            this.scroll = Math.max(0, this.scroll - 1);
        } else if (delta < 0) {
            this.scroll = this.scroll + 1;
        }
        return true;
    }

    private static int stateColor(QuestProgress.State state) {
        if (state == null) {
            return ReferenceStyle.TEXT_DIM;
        }
        return switch (state) {
            case COMPLETED -> ReferenceStyle.GREEN;
            case ACTIVE -> ReferenceStyle.BLUE;
            case LOCKED -> ReferenceStyle.TEXT_DIM;
        };
    }

    private static String stateGlyph(QuestProgress.State state) {
        if (state == null) {
            return "-";
        }
        return switch (state) {
            case COMPLETED -> "\u2714"; // check mark
            case ACTIVE -> "\u25B6";    // right-pointing triangle
            case LOCKED -> "\u25CF";    // filled circle
        };
    }

    private static boolean isIn(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
