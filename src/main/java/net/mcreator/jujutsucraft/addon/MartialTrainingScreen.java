package net.mcreator.jujutsucraft.addon;

import java.util.List;
import java.util.Locale;

import net.mcreator.jujutsucraft.addon.combat.MartialSkills;
import net.mcreator.jujutsucraft.addon.ui.ReferenceStyle;
import net.mcreator.jujutsucraft.addon.ui.SkillView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Martial Training screen styled after DomainMasteryScreen: responsive dark panel,
 * animated header, item-backed skill cards, level pips, hover tooltips and matching UI sounds.
 */
public class MartialTrainingScreen extends Screen {

    private static final int PANEL_W = 640;
    private static final int PANEL_H = 640;
    private static final int HEADER_H = 142;
    private static final int FOOTER_H = 56;
    private static final int SKILL_ROW = 78;
    private static final int SKILL_COL_W = 292;
    private static final int SKILL_GAP_X = 16;
    private static final int SKILL_GAP_Y = 10;

    private static final int TITLE_BASE_COLOR = 0xE0F2FE;
    private static final int TITLE_SHADOW_COLOR = 0x0C4A6E;

    private int drawW = PANEL_W;
    private int drawH = PANEL_H;
    private int drawHeaderH = HEADER_H;
    private int drawFooterH = FOOTER_H;
    private int drawSkillRow = SKILL_ROW;
    private int drawSkillColW = SKILL_COL_W;
    private int drawSkillGapX = SKILL_GAP_X;
    private int drawSkillGapY = SKILL_GAP_Y;
    private int drawSkillColumns = 2;
    private int panelX;
    private int panelY;
    private double scrollOffset = 0.0D;

    private float fontScale = 1.0f;
    private float openAnim = 0.0f;
    private float pulseTick = 0.0f;
    private long lastPulse = 0L;
    private final long openTimeMs;
    private boolean playedOpenSound = false;

    private int hoveredSkill = -1;
    private final boolean[] hoveredPlus = new boolean[MartialSkills.Skill.values().length];
    private boolean hoveredReset = false;
    private boolean hoveredClose = false;
    private int lastHoveredControl = -1;

    public MartialTrainingScreen() {
        super(Component.literal("Martial Training"));
        this.openTimeMs = System.currentTimeMillis();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        this.computeResponsiveLayout();
        this.playOpenSound();
    }

    @Override
    public void tick() {
        super.tick();
        long now = System.currentTimeMillis();
        float elapsed = (float)(now - this.openTimeMs) / 300.0f;
        this.openAnim = Math.max(0.0f, Math.min(1.0f, elapsed));
        if (this.lastPulse == 0L || now - this.lastPulse >= 50L) {
            this.pulseTick += 1.0f;
            this.lastPulse = now;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.computeResponsiveLayout();
        this.renderBackground(g);
        if (Minecraft.getInstance().player == null) {
            return;
        }

        this.updateHoverState(mouseX, mouseY);
        int hoveredControl = this.getHoveredControlId();
        if (hoveredControl != this.lastHoveredControl) {
            if (hoveredControl >= 0) {
                ReferenceStyle.playHover(hoveredControl);
            }
            this.lastHoveredControl = hoveredControl;
        }

        this.drawPanelBackground(g);
        this.drawHeader(g);
        this.drawSkillGrid(g, mouseX, mouseY);
        this.drawFooter(g);
        if (this.hoveredSkill >= 0) {
            this.drawSkillTooltip(g, mouseX, mouseY, this.hoveredSkill);
        }
    }

    private void computeResponsiveLayout() {
        int availW = Math.max(180, (int)(this.width * 0.9f));
        int availH = Math.max(180, (int)(this.height * 0.9f));
        this.fontScale = Math.min(1.0f, Math.min((float)availW / PANEL_W, (float)availH / PANEL_H));
        this.drawW = Math.max(180, Math.round(PANEL_W * this.fontScale));
        this.drawH = Math.max(180, Math.round(PANEL_H * this.fontScale));
        this.drawHeaderH = Math.max(96, Math.round(HEADER_H * this.fontScale));
        this.drawFooterH = Math.max(38, Math.round(FOOTER_H * this.fontScale));
        this.drawSkillRow = Math.max(58, Math.round(SKILL_ROW * this.fontScale));
        this.drawSkillGapX = Math.max(8, Math.round(SKILL_GAP_X * this.fontScale));
        this.drawSkillGapY = Math.max(6, Math.round(SKILL_GAP_Y * this.fontScale));
        int sidePad = Math.max(12, Math.round(18.0f * this.fontScale));
        int skillAreaW = Math.max(120, this.drawW - sidePad * 2);
        this.drawSkillColumns = skillAreaW >= 360 ? 2 : 1;
        int totalGap = this.drawSkillGapX * (this.drawSkillColumns - 1);
        this.drawSkillColW = Math.max(116, (skillAreaW - totalGap) / this.drawSkillColumns);
        this.panelX = (this.width - this.drawW) / 2;
        this.panelY = (this.height - this.drawH) / 2;
        this.clampSkillScroll();
    }

    private void updateHoverState(int mx, int my) {
        this.hoveredSkill = -1;
        for (int i = 0; i < this.hoveredPlus.length; i++) {
            this.hoveredPlus[i] = false;
        }

        MartialSkills.Skill[] skills = MartialSkills.Skill.values();
        int startX = this.getSkillStartX();
        int startY = this.getSkillStartY();
        int columns = this.getSkillColumns();
        boolean inViewport = this.isInSkillViewport(mx, my);
        for (int i = 0; i < skills.length; i++) {
            int row = i / columns;
            int col = i % columns;
            int x = startX + col * (this.drawSkillColW + this.drawSkillGapX);
            int y = startY + row * (this.drawSkillRow + this.drawSkillGapY);
            if (inViewport && isIn(mx, my, x, y, this.drawSkillColW, this.drawSkillRow)) {
                this.hoveredSkill = i;
            }
            int[] plus = this.getPlusBtnBounds(i);
            this.hoveredPlus[i] = inViewport && isIn(mx, my, plus[0], plus[1], plus[2], plus[3]);
        }
        int[] reset = this.getResetBtnBounds();
        int[] close = this.getCloseBtnBounds();
        this.hoveredReset = isIn(mx, my, reset[0], reset[1], reset[2], reset[3]);
        this.hoveredClose = isIn(mx, my, close[0], close[1], close[2], close[3]);
    }

    private void drawPanelBackground(GuiGraphics g) {
        int a = Math.round(this.openAnim * 255.0f);
        g.fill(this.panelX - 2, this.panelY - 2, this.panelX + this.drawW + 2, this.panelY - 1,
                ReferenceStyle.argb(Math.round(this.openAnim * 74.0f), ReferenceStyle.BLUE));
        g.fill(this.panelX - 2, this.panelY + this.drawH + 1, this.panelX + this.drawW + 2, this.panelY + this.drawH + 2,
                ReferenceStyle.argb(Math.round(this.openAnim * 66.0f), ReferenceStyle.RED));
        g.fill(this.panelX - 2, this.panelY - 1, this.panelX - 1, this.panelY + this.drawH + 1,
                ReferenceStyle.argb(Math.round(this.openAnim * 58.0f), ReferenceStyle.BLUE));
        g.fill(this.panelX + this.drawW + 1, this.panelY - 1, this.panelX + this.drawW + 2, this.panelY + this.drawH + 1,
                ReferenceStyle.argb(Math.round(this.openAnim * 58.0f), ReferenceStyle.RED));
        ReferenceStyle.fillVerticalGradient(g, this.panelX, this.panelY, this.panelX + this.drawW, this.panelY + this.drawH,
                ReferenceStyle.argb(a, ReferenceStyle.PANEL_TOP), ReferenceStyle.argb(a, ReferenceStyle.PANEL_BOTTOM));
        ReferenceStyle.fillVerticalGradient(g, this.panelX, this.panelY, this.panelX + this.drawW, this.panelY + this.drawHeaderH,
                ReferenceStyle.argb(Math.round(this.openAnim * 248.0f), ReferenceStyle.HEADER_TOP),
                ReferenceStyle.argb(Math.round(this.openAnim * 238.0f), ReferenceStyle.HEADER_BOTTOM));
        ReferenceStyle.fillVerticalGradient(g, this.panelX, this.panelY + this.drawHeaderH,
                this.panelX + this.drawW, this.panelY + this.drawH - this.drawFooterH,
                ReferenceStyle.argb(Math.round(this.openAnim * 230.0f), 0x0C1424),
                ReferenceStyle.argb(Math.round(this.openAnim * 224.0f), 0x060A14));
        ReferenceStyle.fillVerticalGradient(g, this.panelX, this.panelY + this.drawH - this.drawFooterH,
                this.panelX + this.drawW, this.panelY + this.drawH,
                ReferenceStyle.argb(Math.round(this.openAnim * 232.0f), 0x0A1020),
                ReferenceStyle.argb(Math.round(this.openAnim * 226.0f), 0x050813));
        g.fill(this.panelX, this.panelY, this.panelX + this.drawW, this.panelY + 1,
                ReferenceStyle.argb(Math.round(this.openAnim * 156.0f), ReferenceStyle.BLUE));
        g.fill(this.panelX, this.panelY + this.drawH - 1, this.panelX + this.drawW, this.panelY + this.drawH,
                ReferenceStyle.argb(Math.round(this.openAnim * 132.0f), ReferenceStyle.RED));
        g.fill(this.panelX, this.panelY, this.panelX + 1, this.panelY + this.drawH,
                ReferenceStyle.argb(Math.round(this.openAnim * 128.0f), ReferenceStyle.BLUE));
        g.fill(this.panelX + this.drawW - 1, this.panelY, this.panelX + this.drawW, this.panelY + this.drawH,
                ReferenceStyle.argb(Math.round(this.openAnim * 128.0f), ReferenceStyle.RED));
        g.fill(this.panelX, this.panelY + this.drawHeaderH - 1, this.panelX + this.drawW, this.panelY + this.drawHeaderH,
                ReferenceStyle.argb(Math.round(this.openAnim * 72.0f), ReferenceStyle.BLUE));
        g.fill(this.panelX, this.panelY + this.drawH - this.drawFooterH, this.panelX + this.drawW,
                this.panelY + this.drawH - this.drawFooterH + 1,
                ReferenceStyle.argb(Math.round(this.openAnim * 62.0f), ReferenceStyle.BLUE));
    }

    private void drawHeader(GuiGraphics g) {
        Font font = this.font;
        float pulse = (float)(Math.sin(this.pulseTick * 0.09f) * 0.5f + 0.5f);
        String title = "MARTIAL TRAINING";
        int titleMaxW = this.drawW - Math.max(32, Math.round(44.0f * this.fontScale));
        float titleScale = this.resolveFittedTextScale(font, title, titleMaxW, Math.max(0.92f, this.fontScale * 1.18f), 0.52f);
        int titleX = this.panelX + (this.drawW - this.getScaledTextWidth(font, title, titleScale)) / 2;
        int titleY = this.panelY + Math.max(10, Math.round(14.0f * this.fontScale));
        this.drawRestrainedTitle(g, font, title, titleX, titleY, Math.round(this.openAnim * 255.0f), pulse, titleScale);

        int pillY = this.panelY + Math.max(42, Math.round(50.0f * this.fontScale));
        int pillH = Math.max(28, Math.round(34.0f * this.fontScale));
        int gap = Math.max(8, Math.round(10.0f * this.fontScale));
        int sidePad = Math.max(16, Math.round(20.0f * this.fontScale));
        int pillW = (this.drawW - sidePad * 2 - gap * 2) / 3;
        int tp = ClientPacketHandler.ClientMartialCache.points;
        int best = ClientPacketHandler.ClientMartialCache.bestCombo;
        int xp = (int)ClientPacketHandler.ClientMartialCache.xp;
        int need = (int)Math.max(1.0, ClientPacketHandler.ClientMartialCache.xpRequired);
        ReferenceStyle.pill(g, this.panelX + sidePad, pillY, pillW, pillH, "TRAINING", tp + " TP",
                tp > 0 ? ReferenceStyle.GREEN : ReferenceStyle.BLUE);
        ReferenceStyle.pill(g, this.panelX + sidePad + pillW + gap, pillY, pillW, pillH, "BEST COMBO", "x" + best,
                best >= 16 ? ReferenceStyle.RED : (best >= 8 ? ReferenceStyle.GOLD : ReferenceStyle.BLUE));
        ReferenceStyle.pill(g, this.panelX + sidePad + 2 * (pillW + gap), pillY, pillW, pillH, "COMBAT XP",
                xp + " / " + need, ReferenceStyle.GOLD);

        int xpBarX = this.panelX + sidePad;
        int xpBarY = pillY + pillH + Math.max(13, Math.round(16.0f * this.fontScale));
        int xpBarW = this.drawW - sidePad * 2;
        int xpBarH = Math.max(5, Math.round(7.0f * this.fontScale));
        String xpText = Math.max(0, need - xp) + " XP TO NEXT TP";
        float xpScale = this.resolveFittedTextScale(font, xpText, xpBarW, Math.max(0.62f, this.fontScale * 0.82f), 0.48f);
        int xpTextX = xpBarX + (xpBarW - this.getScaledTextWidth(font, xpText, xpScale)) / 2;
        this.drawScaledText(g, font, xpText, xpTextX, xpBarY - this.getScaledTextHeight(font, xpScale) - 2,
                ReferenceStyle.argb(Math.round(this.openAnim * 230.0f), ReferenceStyle.TEXT_MID), xpScale);
        this.drawXpBar(g, xpBarX, xpBarY, xpBarW, xpBarH);
    }

    private void drawXpBar(GuiGraphics g, int x, int y, int w, int h) {
        int a = Math.round(this.openAnim * 255.0f);
        int xp = (int)ClientPacketHandler.ClientMartialCache.xp;
        int need = (int)Math.max(1.0, ClientPacketHandler.ClientMartialCache.xpRequired);
        float progress = Math.max(0.0f, Math.min(1.0f, (float)xp / (float)need));
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, ReferenceStyle.argb(Math.round(this.openAnim * 92.0f), ReferenceStyle.BLUE));
        ReferenceStyle.fillVerticalGradient(g, x, y, x + w, y + h,
                ReferenceStyle.argb(Math.round(this.openAnim * 238.0f), 0x0B1427),
                ReferenceStyle.argb(Math.round(this.openAnim * 218.0f), 0x050812));
        int fill = Math.round(w * progress);
        if (fill > 0) {
            int color = progress >= 1.0f ? ReferenceStyle.GREEN : ReferenceStyle.BLUE;
            ReferenceStyle.fillVerticalGradient(g, x, y, x + fill, y + h,
                    ReferenceStyle.argb(a, color), ReferenceStyle.argb(a, ReferenceStyle.blend(color, 0x02040A, 0.62f)));
            if (fill >= 2) {
                g.fill(x + fill - 2, y, x + fill, y + h, ReferenceStyle.argb(a, 0xE0F2FE));
            }
        }
        g.fill(x, y, x + w, y + 1, ReferenceStyle.argb(Math.round(this.openAnim * 190.0f), ReferenceStyle.BLUE));
        g.fill(x, y + h - 1, x + w, y + h, ReferenceStyle.argb(Math.round(this.openAnim * 120.0f), ReferenceStyle.BLUE));
    }

    private void drawSkillGrid(GuiGraphics g, int mx, int my) {
        this.clampSkillScroll();
        MartialSkills.Skill[] skills = MartialSkills.Skill.values();
        int startX = this.getSkillStartX();
        int startY = this.getSkillStartY();
        int columns = this.getSkillColumns();
        int points = ClientPacketHandler.ClientMartialCache.points;
        int clipTop = this.getSkillViewportTop();
        int clipBottom = this.getSkillViewportBottom();
        if (clipBottom <= clipTop) {
            return;
        }
        g.enableScissor(this.panelX + 1, clipTop, this.panelX + this.drawW - 1, clipBottom);
        for (int i = 0; i < skills.length; i++) {
            int row = i / columns;
            int col = i % columns;
            int x = startX + col * (this.drawSkillColW + this.drawSkillGapX);
            int y = startY + row * (this.drawSkillRow + this.drawSkillGapY);
            if (y + this.drawSkillRow < clipTop || y > clipBottom) {
                continue;
            }
            int level = ClientPacketHandler.ClientMartialCache.skillLevel(i);
            SkillView.SkillRow model = SkillView.buildRow(skills[i], level, points);
            this.drawSkillCard(g, skills[i], model, i, x, y, this.drawSkillColW, this.drawSkillRow, mx, my);
        }
        g.disableScissor();
        this.drawSkillScrollbar(g);
    }

    private void drawSkillCard(GuiGraphics g, MartialSkills.Skill skill, SkillView.SkillRow model, int index,
                               int x, int y, int w, int h, int mx, int my) {
        Font font = this.font;
        int a = Math.round(this.openAnim * 255.0f);
        boolean hover = this.hoveredSkill == index;
        int accent = this.skillColor(index);
        int cardPad = Math.max(1, Math.round(this.fontScale * 2.0f));
        int stripW = Math.max(2, Math.round(this.fontScale * 5.0f));
        int left = x + cardPad;
        int top = y + cardPad;
        int right = x + w - cardPad;
        int bottom = y + h - cardPad;
        int cardTopColor = ReferenceStyle.blend(accent, ReferenceStyle.ROW_HOVER, hover ? 0.18f : 0.08f);
        ReferenceStyle.fillVerticalGradient(g, left, top, right, bottom,
                ReferenceStyle.argb(Math.round(this.openAnim * (hover ? 238.0f : 214.0f)), cardTopColor),
                ReferenceStyle.argb(Math.round(this.openAnim * (hover ? 218.0f : 194.0f)), ReferenceStyle.ROW));
        g.fill(left, top, left + stripW, bottom, ReferenceStyle.argb(a, accent));
        g.fill(left, top, right, top + 1, ReferenceStyle.argb(Math.round(this.openAnim * (hover ? 150.0f : 82.0f)), accent));
        if (hover) {
            g.fill(left + stripW, bottom - 1, right, bottom, ReferenceStyle.argb(Math.round(this.openAnim * 76.0f), accent));
        }

        int iconPad = Math.max(7, Math.round(this.fontScale * 8.0f));
        int slotSize = Math.max(14, Math.round(19.0f * this.fontScale));
        int slotX = x + iconPad;
        int slotY = y + Math.max(8, Math.round(9.0f * this.fontScale));
        ReferenceStyle.fillVerticalGradient(g, slotX, slotY, slotX + slotSize, slotY + slotSize,
                ReferenceStyle.argb(Math.round(this.openAnim * 232.0f), 0x111A2D),
                ReferenceStyle.argb(Math.round(this.openAnim * 216.0f), 0x050812));
        g.fill(slotX, slotY, slotX + slotSize, slotY + 1, ReferenceStyle.argb(Math.round(this.openAnim * 128.0f), accent));
        g.fill(slotX, slotY + slotSize - 1, slotX + slotSize, slotY + slotSize,
                ReferenceStyle.argb(Math.round(this.openAnim * 78.0f), accent));
        this.drawLayeredItemScaled(g, this.skillItem(skill), slotX + 1, slotY + 1, Math.max(10, slotSize - 2), 160.0);

        int contentLeft = slotX + slotSize + Math.max(7, Math.round(this.fontScale * 8.0f));
        int[] plus = this.getPlusBtnBounds(index);
        int contentRight = plus[0] - Math.max(6, Math.round(this.fontScale * 8.0f));
        int headerMaxW = Math.max(26, contentRight - contentLeft);
        float nameScale = this.resolveFittedTextScale(font, model.name(), headerMaxW, 1.0f, 0.62f);
        float tagScale = this.resolveFittedTextScale(font, this.skillTagline(skill), headerMaxW, 0.84f, 0.52f);
        int nameY = slotY + 1;
        int tagY = nameY + this.getScaledTextHeight(font, nameScale) + 1;
        this.drawScaledText(g, font, model.name(), contentLeft, nameY,
                ReferenceStyle.argb(a, ReferenceStyle.TEXT), nameScale);
        this.drawScaledText(g, font, this.skillTagline(skill), contentLeft, tagY,
                ReferenceStyle.argb(Math.round(this.openAnim * 176.0f), ReferenceStyle.TEXT_MID), tagScale);

        String lvlText = model.level() + "/" + model.maxLevel();
        this.drawRightAlignedFittedText(g, font, lvlText, plus[0] - Math.max(7, Math.round(this.fontScale * 8.0f)),
                nameY, ReferenceStyle.argb(a, model.level() > 0 ? ReferenceStyle.GOLD : ReferenceStyle.TEXT_MID),
                Math.max(22, Math.round(38.0f * this.fontScale)), 0.92f, 0.62f);

        int pipX = slotX;
        int pipW = Math.max(24, contentRight - pipX);
        int pipH = Math.max(3, Math.round(5.0f * this.fontScale));
        int pipY = y + h - Math.max(28, Math.round(31.0f * this.fontScale));
        this.drawLevelPips(g, pipX, pipY, pipW, pipH, model.level(), model.maxLevel(), accent);

        String stat = this.levelValue(skill, model.level());
        float statScale = this.resolveFittedTextScale(font, stat, pipW, 0.72f, 0.48f);
        int statColor = model.level() > 0 ? accent : ReferenceStyle.TEXT_DIM;
        this.drawScaledText(g, font, stat, pipX, pipY + pipH + Math.max(4, Math.round(this.fontScale * 5.0f)),
                ReferenceStyle.argb(a, statColor), statScale);

        this.drawPlusButton(g, plus, model.canUpgrade(), model.maxed(), this.hoveredPlus[index], accent);
    }

    private void drawLevelPips(GuiGraphics g, int x, int y, int w, int h, int level, int maxLevel, int accent) {
        int a = Math.round(this.openAnim * 255.0f);
        ReferenceStyle.fillVerticalGradient(g, x, y, x + w, y + h,
                ReferenceStyle.argb(Math.round(this.openAnim * 220.0f), 0x0B1427),
                ReferenceStyle.argb(Math.round(this.openAnim * 190.0f), 0x050812));
        for (int p = 0; p < maxLevel; p++) {
            int start = x + p * w / maxLevel;
            int end = x + (p + 1) * w / maxLevel;
            int alpha = p < level ? a : Math.round(a * 0.125f);
            int col = ReferenceStyle.argb(alpha, accent);
            if (end - start <= 2) {
                g.fill(start, y, end, y + h, col);
            } else {
                g.fill(start + 1, y, end - 1, y + h, col);
            }
        }
    }

    private void drawPlusButton(GuiGraphics g, int[] bounds, boolean enabled, boolean maxed, boolean hover, int accent) {
        int a = Math.round(this.openAnim * 255.0f);
        int x = bounds[0];
        int y = bounds[1];
        int w = bounds[2];
        int h = bounds[3];
        int base = maxed ? ReferenceStyle.GOLD : 0x059669;
        int color = enabled ? (hover ? 0x10B981 : base) : 0x333333;
        int fillAlpha = enabled || maxed ? a : Math.round(a * 0.22f);
        ReferenceStyle.fillVerticalGradient(g, x, y, x + w, y + h,
                ReferenceStyle.argb(fillAlpha, ReferenceStyle.blend(color, 0x070B16, 0.35f)),
                ReferenceStyle.argb(Math.round(fillAlpha * 0.78f), 0x02040A));
        g.fill(x, y, x + w, y + 1, ReferenceStyle.argb(Math.round(fillAlpha * 0.72f), maxed ? accent : color));
        g.fill(x, y + h - 1, x + w, y + h, ReferenceStyle.argb(Math.round(fillAlpha * 0.45f), maxed ? accent : color));
        int symbolColor = ReferenceStyle.argb(enabled || maxed ? a : Math.round(a * 0.30f),
                enabled || maxed ? ReferenceStyle.TEXT : ReferenceStyle.TEXT_DIM);
        int cx = x + w / 2;
        int cy = y + h / 2;
        int arm = Math.max(2, Math.min(w, h) / 3);
        int thick = Math.max(1, Math.round(this.fontScale * 1.5f));
        g.fill(cx - arm, cy - thick, cx + arm + 1, cy + thick + 1, symbolColor);
        if (!maxed) {
            g.fill(cx - thick, cy - arm, cx + thick + 1, cy + arm + 1, symbolColor);
        }
    }

    private void drawFooter(GuiGraphics g) {
        this.drawActionButton(g, this.getResetBtnBounds(), "RESET", this.hoveredReset, ReferenceStyle.BLUE, ReferenceStyle.GOLD, true);
        this.drawActionButton(g, this.getCloseBtnBounds(), "CLOSE", this.hoveredClose, ReferenceStyle.RED, ReferenceStyle.RED, false);
    }

    private void drawActionButton(GuiGraphics g, int[] bounds, String text, boolean hover, int baseColor, int hoverColor, boolean stripe) {
        Font font = this.font;
        int a = Math.round(this.openAnim * 255.0f);
        int x = bounds[0];
        int y = bounds[1];
        int w = bounds[2];
        int h = bounds[3];
        int accent = hover ? hoverColor : baseColor;
        ReferenceStyle.fillVerticalGradient(g, x, y, x + w, y + h,
                ReferenceStyle.argb(a, ReferenceStyle.blend(accent, 0x070B16, hover ? 0.42f : 0.22f)),
                ReferenceStyle.argb(Math.round(a * 0.82f), 0x02040A));
        g.fill(x, y, x + w, y + 1, ReferenceStyle.argb(hover ? a : Math.round(a * 0.72f), accent));
        g.fill(x, y + h - 1, x + w, y + h, ReferenceStyle.argb(Math.round(a * 0.45f), accent));
        if (stripe) {
            g.fill(x + 2, y + 2, x + 4, y + h - 2, ReferenceStyle.argb(Math.round(a * 0.56f), accent));
        }
        float scale = this.resolveFittedTextScale(font, text, w - Math.max(8, Math.round(this.fontScale * 10.0f)), 1.0f, 0.72f);
        int tx = x + (w - this.getScaledTextWidth(font, text, scale)) / 2;
        int ty = y + (h - this.getScaledTextHeight(font, scale)) / 2;
        this.drawScaledText(g, font, text, tx, ty, ReferenceStyle.argb(a, ReferenceStyle.TEXT), scale);
    }

    private void drawSkillTooltip(GuiGraphics g, int mx, int my, int index) {
        Font font = this.font;
        MartialSkills.Skill skill = MartialSkills.Skill.values()[index];
        int level = ClientPacketHandler.ClientMartialCache.skillLevel(index);
        int points = ClientPacketHandler.ClientMartialCache.points;
        SkillView.SkillRow row = SkillView.buildRow(skill, level, points);
        int accent = this.skillColor(index);

        String title = row.name();
        String body = row.description()
                + "\nCurrent: " + this.levelValue(skill, level)
                + "\nNext: " + this.nextLevelValue(skill, level)
                + "\nCost: " + (row.maxed() ? "MAX" : row.costForNext() + " TP")
                + (row.locked() ? " (have " + points + ")" : "");
        int maxDescWidth = Math.max(170, Math.min(300, this.width / 2));
        List<FormattedCharSequence> lines = font.split((FormattedText)Component.literal(body), maxDescWidth);
        int maxW = font.width(title);
        for (FormattedCharSequence line : lines) {
            maxW = Math.max(maxW, font.width(line));
        }
        int rawW = maxW + 20;
        int rawH = 9 + lines.size() * 9 + 16;
        float scale = this.resolveTooltipScale(rawW, rawH);
        int tw = Math.round(rawW * scale);
        int th = Math.round(rawH * scale);
        int tx = mx + 16;
        int ty = my - th - 4;
        if (tx + tw > this.width) {
            tx = mx - tw - 4;
        }
        if (ty < 0) {
            ty = my + 16;
        }

        g.pose().pushPose();
        g.pose().translate(0.0, 0.0, 420.0);
        ReferenceStyle.fillVerticalGradient(g, tx, ty, tx + tw, ty + th,
                ReferenceStyle.argb(248, 0x0F1728), ReferenceStyle.argb(244, 0x040711));
        g.fill(tx, ty, tx + tw, ty + 1, ReferenceStyle.argb(230, accent));
        g.fill(tx, ty + th - 1, tx + tw, ty + th, ReferenceStyle.argb(160, accent));
        g.fill(tx, ty, tx + 1, ty + th, ReferenceStyle.argb(130, accent));
        g.fill(tx + tw - 1, ty, tx + tw, ty + th, ReferenceStyle.argb(130, accent));
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, title, Math.round((tx + 10) / scale), Math.round((ty + 7) / scale),
                ReferenceStyle.argb(255, accent), false);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), Math.round((tx + 10) / scale),
                    Math.round((ty + 16 + i * 9) / scale), ReferenceStyle.argb(255, ReferenceStyle.TEXT_MID), false);
        }
        g.pose().popPose();
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (Minecraft.getInstance().player == null) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        this.computeResponsiveLayout();
        int mx = (int)mouseX;
        int my = (int)mouseY;

        int[] close = this.getCloseBtnBounds();
        if (isIn(mx, my, close[0], close[1], close[2], close[3])) {
            this.playCloseSound();
            this.onClose();
            return true;
        }
        int[] reset = this.getResetBtnBounds();
        if (isIn(mx, my, reset[0], reset[1], reset[2], reset[3])) {
            this.playResetSound();
            ModNetworking.CHANNEL.sendToServer(new ModNetworking.MartialTrainingSkillPacket(
                    ModNetworking.MartialTrainingSkillPacket.OP_RESET, -1));
            return true;
        }

        MartialSkills.Skill[] skills = MartialSkills.Skill.values();
        int points = ClientPacketHandler.ClientMartialCache.points;
        if (this.isInSkillViewport(mx, my)) {
            for (int i = 0; i < skills.length; i++) {
                int[] plus = this.getPlusBtnBounds(i);
                if (!isIn(mx, my, plus[0], plus[1], plus[2], plus[3])) {
                    continue;
                }
                int level = ClientPacketHandler.ClientMartialCache.skillLevel(i);
                SkillView.SkillRow model = SkillView.buildRow(skills[i], level, points);
                if (model.canUpgrade()) {
                    this.playUpgradeSound();
                    ModNetworking.CHANNEL.sendToServer(new ModNetworking.MartialTrainingSkillPacket(
                            ModNetworking.MartialTrainingSkillPacket.OP_UPGRADE, i));
                } else {
                    ReferenceStyle.playLock();
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        this.computeResponsiveLayout();
        int mx = (int)mouseX;
        int my = (int)mouseY;
        if (this.getMaxSkillScroll() > 0 && this.isInSkillViewport(mx, my)) {
            double step = Math.max(18.0D, this.drawSkillRow * 0.55D);
            this.scrollOffset -= delta * step;
            this.clampSkillScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private int getHoveredControlId() {
        for (int i = 0; i < this.hoveredPlus.length; i++) {
            if (this.hoveredPlus[i]) {
                return 200 + i;
            }
        }
        if (this.hoveredSkill >= 0) {
            return 100 + this.hoveredSkill;
        }
        if (this.hoveredReset) {
            return 400;
        }
        if (this.hoveredClose) {
            return 401;
        }
        return -1;
    }

    private int[] getPlusBtnBounds(int idx) {
        int columns = this.getSkillColumns();
        int row = idx / columns;
        int col = idx % columns;
        int x = this.getSkillStartX() + col * (this.drawSkillColW + this.drawSkillGapX);
        int y = this.getSkillStartY() + row * (this.drawSkillRow + this.drawSkillGapY);
        int size = Math.max(18, Math.round(22.0f * this.fontScale));
        return new int[] { x + this.drawSkillColW - size - Math.max(8, Math.round(this.fontScale * 9.0f)),
                y + Math.max(9, Math.round(this.fontScale * 10.0f)), size, size };
    }

    private int[] getResetBtnBounds() {
        int w = Math.max(80, Math.round(96.0f * this.fontScale));
        int h = Math.max(24, Math.round(28.0f * this.fontScale));
        int gap = Math.max(8, Math.round(10.0f * this.fontScale));
        int x = this.panelX + this.drawW - Math.max(16, Math.round(20.0f * this.fontScale)) - w * 2 - gap;
        int y = this.panelY + this.drawH - this.drawFooterH + (this.drawFooterH - h) / 2;
        return new int[] { x, y, w, h };
    }

    private int[] getCloseBtnBounds() {
        int w = Math.max(80, Math.round(96.0f * this.fontScale));
        int h = Math.max(24, Math.round(28.0f * this.fontScale));
        int x = this.panelX + this.drawW - Math.max(16, Math.round(20.0f * this.fontScale)) - w;
        int y = this.panelY + this.drawH - this.drawFooterH + (this.drawFooterH - h) / 2;
        return new int[] { x, y, w, h };
    }

    private int getSkillStartX() {
        int columns = this.getSkillColumns();
        int contentW = this.drawSkillColW * columns + this.drawSkillGapX * (columns - 1);
        return this.panelX + (this.drawW - contentW) / 2;
    }

    private int getSkillStartY() {
        return this.getSkillViewportTop() - (int)Math.round(this.scrollOffset);
    }

    private int getSkillViewportTop() {
        return this.panelY + this.drawHeaderH + Math.max(7, Math.round(this.fontScale * 10.0f));
    }

    private int getSkillViewportBottom() {
        int bottom = this.panelY + this.drawH - this.drawFooterH - Math.max(6, Math.round(this.fontScale * 8.0f));
        return Math.max(this.getSkillViewportTop(), bottom);
    }

    private int getSkillViewportHeight() {
        return Math.max(0, this.getSkillViewportBottom() - this.getSkillViewportTop());
    }

    private int getSkillColumns() {
        return Math.max(1, this.drawSkillColumns);
    }

    private int getSkillContentHeight() {
        int count = MartialSkills.Skill.values().length;
        int rows = Math.max(1, (count + this.getSkillColumns() - 1) / this.getSkillColumns());
        return rows * this.drawSkillRow + Math.max(0, rows - 1) * this.drawSkillGapY;
    }

    private int getMaxSkillScroll() {
        return Math.max(0, this.getSkillContentHeight() - this.getSkillViewportHeight());
    }

    private void clampSkillScroll() {
        int max = this.getMaxSkillScroll();
        if (this.scrollOffset < 0.0D) {
            this.scrollOffset = 0.0D;
        } else if (this.scrollOffset > max) {
            this.scrollOffset = max;
        }
    }

    private boolean isInSkillViewport(int mx, int my) {
        return mx >= this.panelX && mx < this.panelX + this.drawW
                && my >= this.getSkillViewportTop() && my < this.getSkillViewportBottom();
    }

    private void drawSkillScrollbar(GuiGraphics g) {
        int max = this.getMaxSkillScroll();
        if (max <= 0) {
            return;
        }
        int top = this.getSkillViewportTop();
        int bottom = this.getSkillViewportBottom();
        int viewportH = Math.max(1, bottom - top);
        int contentH = Math.max(viewportH, this.getSkillContentHeight());
        int trackW = Math.max(2, Math.round(3.0f * this.fontScale));
        int trackX = this.panelX + this.drawW - Math.max(7, Math.round(9.0f * this.fontScale));
        g.fill(trackX, top, trackX + trackW, bottom, ReferenceStyle.argb(Math.round(this.openAnim * 72.0f), 0x02040A));
        int thumbH = Math.max(14, viewportH * viewportH / contentH);
        int thumbY = top + Math.round((viewportH - thumbH) * (float)(this.scrollOffset / Math.max(1.0D, max)));
        ReferenceStyle.fillVerticalGradient(g, trackX - 1, thumbY, trackX + trackW + 1, thumbY + thumbH,
                ReferenceStyle.argb(Math.round(this.openAnim * 210.0f), ReferenceStyle.BLUE),
                ReferenceStyle.argb(Math.round(this.openAnim * 190.0f), ReferenceStyle.GOLD));
    }

    private String skillTagline(MartialSkills.Skill skill) {
        return switch (skill) {
            case COMBO_MASTERY -> "Hold the chain";
            case GUARD_REFINEMENT -> "Perfect defense";
            case GRAPPLER -> "Open grab routes";
            case BEATDOWN -> "Extend flurries";
            case FLOW_CONTROL -> "Recycle CE";
            case CURSED_BODY -> "Harden the body";
            case DODGE_REFLEX -> "Faster dodge timing";
            case DODGE_CONDITIONING -> "Shorter dodge reset";
            case DODGE_DISTANCE -> "Wider dodge step";
        };
    }

    private String levelValue(MartialSkills.Skill skill, int level) {
        int l = Math.max(0, Math.min(MartialSkills.MAX_LEVEL, level));
        return switch (skill) {
            case COMBO_MASTERY -> "+" + (l * 4) + " ticks combo window";
            case GUARD_REFINEMENT -> "+" + (l * 2) + " guard ticks, " + (l >= MartialSkills.PARRY_UNLOCK_LEVEL ? "parry ready" : "parry Lv.3");
            case GRAPPLER -> l <= 0 ? "Grab locked" : "+" + (l * 20) + " ticks grab hold";
            case BEATDOWN -> l <= 0 ? "Beatdown chain locked" : "+" + (l * 2) + " manual/flurry hits";
            case FLOW_CONTROL -> "+" + String.format(Locale.ROOT, "%.1f", l * 0.5D) + "% max CE per combo hit";
            case CURSED_BODY -> "-" + (l * 4) + "% all damage taken";
            case DODGE_REFLEX -> "-" + (l * 2) + " dodge cd, +" + l + " I-frame";
            case DODGE_CONDITIONING -> "-" + (l * 2) + " extra dodge cd";
            case DODGE_DISTANCE -> "+" + String.format(Locale.ROOT, "%.1f", l * 0.1D) + " block dodge";
        };
    }

    private String nextLevelValue(MartialSkills.Skill skill, int level) {
        if (level >= MartialSkills.MAX_LEVEL) {
            return "Maximum level reached";
        }
        return this.levelValue(skill, level + 1);
    }

    private ItemStack skillItem(MartialSkills.Skill skill) {
        return switch (skill) {
            case COMBO_MASTERY -> new ItemStack(Items.CLOCK);
            case GUARD_REFINEMENT -> new ItemStack(Items.SHIELD);
            case GRAPPLER -> new ItemStack(Items.LEAD);
            case BEATDOWN -> new ItemStack(Items.NETHERITE_SWORD);
            case FLOW_CONTROL -> new ItemStack(Items.EXPERIENCE_BOTTLE);
            case CURSED_BODY -> new ItemStack(Items.NETHERITE_CHESTPLATE);
            case DODGE_REFLEX -> new ItemStack(Items.FEATHER);
            case DODGE_CONDITIONING -> new ItemStack(Items.RABBIT_FOOT);
            case DODGE_DISTANCE -> new ItemStack(Items.COMPASS);
        };
    }

    private int skillColor(int index) {
        return switch (index % 6) {
            case 0 -> ReferenceStyle.BLUE;
            case 1 -> ReferenceStyle.GREEN;
            case 2 -> ReferenceStyle.GOLD;
            case 3 -> ReferenceStyle.RED;
            case 4 -> 0xC084FC;
            default -> 0xB8D8D8;
        };
    }

    private void drawRestrainedTitle(GuiGraphics g, Font font, String title, int x, int y, int alpha, float pulse, float scale) {
        int clamped = Math.max(0, Math.min(255, alpha));
        int shadow = Math.round(clamped * 0.70f);
        int shadowCol = ReferenceStyle.argb(shadow, TITLE_SHADOW_COLOR);
        this.drawScaledText(g, font, title, x + 1, y + 1, shadowCol, scale);
        this.drawScaledText(g, font, title, x - 1, y + 1, shadowCol, scale);
        this.drawScaledText(g, font, title, x + 1, y - 1, shadowCol, scale);
        this.drawScaledText(g, font, title, x, y, ReferenceStyle.argb(clamped, TITLE_BASE_COLOR), scale);
        int glow = Math.round(clamped * pulse * 0.35f);
        if (glow > 0) {
            this.drawScaledText(g, font, title, x, y, ReferenceStyle.argb(glow, TITLE_BASE_COLOR), scale);
        }
    }

    private void drawScaledText(GuiGraphics g, Font font, String text, int x, int y, int color, float scale) {
        float s = this.normalizeReadableTextScale(scale);
        g.pose().pushPose();
        g.pose().translate(0.0, 0.0, 200.0);
        g.pose().scale(s, s, 1.0f);
        g.drawString(font, text, Math.round(x / s), Math.round(y / s), color, false);
        g.pose().popPose();
    }

    private void drawRightAlignedFittedText(GuiGraphics g, Font font, String text, int rightX, int y, int color,
                                            int maxWidth, float maxScale, float minScale) {
        float scale = this.resolveFittedTextScale(font, text, maxWidth, maxScale, minScale);
        int x = rightX - this.getScaledTextWidth(font, text, scale);
        this.drawScaledText(g, font, text, x, y, color, scale);
    }

    private void drawLayeredItemScaled(GuiGraphics g, ItemStack item, int x, int y, int size, double z) {
        float scale = Math.max(0.1f, (float)size / 16.0f);
        g.pose().pushPose();
        g.pose().translate(x, y, z);
        g.pose().scale(scale, scale, 1.0f);
        g.renderItem(item, 0, 0);
        g.pose().popPose();
    }

    private float resolveFittedTextScale(Font font, String text, int maxWidth, float maxScale, float minScale) {
        if (text == null || text.isEmpty()) {
            return this.normalizeReadableTextScale(maxScale);
        }
        float high = this.normalizeReadableTextScale(maxScale);
        float low = Math.max(0.01f, Math.min(high, minScale));
        if (font.width(text) * high <= maxWidth) {
            return high;
        }
        for (int i = 0; i < 12; i++) {
            float mid = (low + high) * 0.5f;
            if (font.width(text) * mid <= maxWidth) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return Math.max(0.01f, low);
    }

    private float normalizeReadableTextScale(float scale) {
        return Math.max(0.01f, scale);
    }

    private int getScaledTextWidth(Font font, String text, float scale) {
        return Math.round(font.width(text == null ? "" : text) * this.normalizeReadableTextScale(scale));
    }

    private int getScaledTextHeight(Font font, float scale) {
        return Math.max(1, Math.round(9.0f * this.normalizeReadableTextScale(scale)));
    }

    private float resolveTooltipScale(int rawW, int rawH) {
        float maxW = Math.max(80.0f, this.width - 24.0f);
        float maxH = Math.max(80.0f, this.height - 24.0f);
        return Math.min(1.0f, Math.min(maxW / Math.max(1, rawW), maxH / Math.max(1, rawH)));
    }

    private void playOpenSound() {
        if (!this.playedOpenSound) {
            ReferenceStyle.playOpen();
            this.playedOpenSound = true;
        }
    }

    private void playUpgradeSound() {
        this.playUi(() -> SoundEvents.EXPERIENCE_ORB_PICKUP, 0.16f, 0.92f);
    }

    private void playResetSound() {
        this.playUi(() -> SoundEvents.ENCHANTMENT_TABLE_USE, 0.14f, 0.78f);
    }

    private void playCloseSound() {
        this.playUi(() -> SoundEvents.CHEST_CLOSE, 0.14f, 0.96f);
    }

    private void playUi(java.util.function.Supplier<SoundEvent> eventSupplier, float volume, float pitch) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.getSoundManager() == null) {
                return;
            }
            SoundEvent event = eventSupplier.get();
            if (event == null) {
                return;
            }
            SoundInstance instance = SimpleSoundInstance.forUI(event, volume, pitch);
            if (instance != null) {
                mc.getSoundManager().play(instance);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isIn(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
