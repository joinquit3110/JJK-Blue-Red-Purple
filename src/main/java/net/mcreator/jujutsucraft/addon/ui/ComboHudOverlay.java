package net.mcreator.jujutsucraft.addon.ui;

import com.mojang.math.Axis;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.ClientPacketHandler.ClientMartialCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * Combo_HUD overlay, rebuilt as a <b>thin presentation layer</b> over the pure helpers
 * ({@link UiLayout}, {@link HudVisibility}, {@link ComboDisplay}, {@link ComboAnimations},
 * {@link DodgeFeedback}) and the {@link ReferenceStyle} draw/palette source of truth.
 *
 * <p>The overlay itself only: anchors to the top-right corner, gates
 * the whole HUD by {@link HudVisibility#comboHudVisible}, draws the Combo_Counter "xN" colored by
 * {@link ComboDisplay#comboColor} (tweened as heat changes), and draws each Thin_Line_Indicator
 * (Combo_Time_Bar / Grab_Bar / Beatdown_Bar / Dodge_Cooldown_Line) independently — each toggled by its
 * own {@link HudVisibility} per-line predicate and drained by its ratio getter. Pop / milestone / decay
 * animations come from {@link ComboAnimations} gated by {@link ComboAnimationSettings}, and the dodge
 * flash comes from {@link DodgeFeedback}. Every value is read from the read-only {@link ClientMartialCache}.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ComboHudOverlay implements IGuiOverlay {

    /** Shared overlay instance registered by the client wiring (task 17.1). */
    public static final ComboHudOverlay INSTANCE = new ComboHudOverlay();
    /** Forge overlay id used at registration time. */
    public static final String OVERLAY_ID = "martial_combo";

    /** Max cache age (ms) before the synced combo data is considered stale and the HUD is hidden. */
    private static final long MAX_AGE_MS = 5_000L;

    // --- Layout (small center-right combat readout) ---
    private static final int BOX_W = 74;
    private static final int BOX_H = 56;
    private static final int MARGIN = 8;
    private static final int BAR_H = 3;

    // --- Animation tuning (durations clamped into their bands by ComboAnimations) ---
    private static final long POP_MS = ComboAnimations.clampPopDurationMs(140L);
    private static final long MILESTONE_MS = ComboAnimations.clampMilestoneDurationMs(280L);
    private static final float POP_PEAK = 1.6f;
    private static final float POP_BASE = 1.0f;

    // --- Animation state (single overlay instance) ---
    private int lastHits = 0;
    private int lastColor = ComboDisplay.COLOR_BUILDING;
    private boolean wasActive = false;
    private long popStartMs = -1L;
    private long milestoneStartMs = -1L;
    private int milestoneFromColor = ComboDisplay.COLOR_BUILDING;
    private ComboHudOverlay() {
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics gfx, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }

        // Gate the whole HUD: gamerule off OR stale cache -> draw nothing (Req 4.16), and reset anim state.
        boolean gameruleOn = AddonGameRules.clientEnabled(mc.level, AddonGameRules.COMBO_HUD_ENABLED);
        Font font = mc.font;
        UiLayout.PanelRect box = UiLayout.anchorCenterRight(screenWidth, screenHeight, BOX_W, BOX_H, MARGIN);

        // Beatdown_Clash bar: a single thin tug-of-war line (no panel), driven by its own per-tick
        // snapshot freshness so it shows during a clash even if the combo cache itself is stale.
        // Rendered centered just above the crosshair (not in the combo corner) so the mash duel reads
        // as the focal point of the fight.
        if (gameruleOn && ClientMartialCache.clashFresh()) {
            drawClashBar(gfx, font, screenWidth, screenHeight);
        }

        boolean fresh = ClientMartialCache.isFresh(MAX_AGE_MS);
        if (!gameruleOn || !fresh) {
            resetAnimations();
            return;
        }

        int state = ClientMartialCache.state;
        int hits = ClientMartialCache.hitCount;
        long now = System.currentTimeMillis();

        boolean popOn = ComboAnimationSettings.hitPopEnabled();
        boolean milestoneOn = ComboAnimationSettings.milestoneEnabled();
        // gameruleOn && fresh are already true here, so this is exactly "the combo is active".
        boolean active = HudVisibility.comboHudVisible(gameruleOn, state, hits, fresh);

        if (active) {
            // Combo_Hit_Animation: restart the pop whenever the hit count grows.
            if (hits > lastHits) {
                popStartMs = now;
            }
            // Milestone_Transition: tween from the previous color whenever the milestone color changes.
            int color = ComboDisplay.comboColor(hits);
            if (color != lastColor) {
                milestoneFromColor = lastColor;
                milestoneStartMs = now;
            }
            lastColor = color;
            lastHits = hits;
            wasActive = true;

            float scale = ComboAnimations.hitPopScale(now - popStartMs, POP_MS, POP_PEAK, POP_BASE, popOn);
            int counterColor = milestoneStartMs >= 0L
                    ? ComboAnimations.milestoneColor(milestoneFromColor, lastColor, now - milestoneStartMs,
                    MILESTONE_MS, milestoneOn)
                    : lastColor;
            int counterAlpha = alpha(ComboAnimations.readableAlpha(1.0f));

            drawCounter(gfx, font, box, hits, scale, counterColor, counterAlpha, now);
            drawCombinedBar(gfx, box, state, hits, now, counterAlpha);
            drawFlash(gfx, box, now);
            return;
        }

        // Combo reset to zero: hide the counter/bar immediately. The dodge flash is independent.
        resetAnimations();
        // No active combo: only the independent dodge flash may show.
        drawFlash(gfx, box, now);
    }

    /**
     * Draws the Beatdown_Clash tug-of-war as a <b>single thin bar centered just above the crosshair</b>
     * (screen center), so the mash duel is the focal point of the fight rather than tucked in the combo
     * corner.
     *
     * <p>The visual language is borrowed from the addon's Domain_Clash bar ({@code ClashHudOverlay#drawBar}):
     * a dark recessed track, the local participant's mash pressure filling from the left (blue) and the
     * opponent's from the right (red), a top highlight / bottom shadow for depth, a faint center reference
     * line, animated shine bands sweeping each half, and a glowing multi-layer gold marker at the split with
     * sparks pulsing around it. It deliberately stays a single thin line (no 380px panel/frame): a gold
     * underline drains with the clash window's remaining time and a "⚔ self : opponent" mash count sits
     * above. VFX/sound for the clash itself come from the server.</p>
     */
    private static void drawClashBar(GuiGraphics gfx, Font font, int screenWidth, int screenHeight) {
        int self = ClientMartialCache.clashSelfMash;
        int opp = ClientMartialCache.clashOpponentMash;
        int total = self + opp;
        float ratio = total <= 0 ? 0.5f : (float) self / (float) total;
        ratio = Math.max(0.0f, Math.min(1.0f, ratio));

        // Centered above the crosshair (screen center), not anchored to the combo corner box.
        int w = Math.min(140, Math.max(90, screenWidth / 5));
        int x = (screenWidth - w) / 2;
        int h = 7;
        int y = screenHeight / 2 - 36;
        // Monotonic ~20Hz tick clock so shine/sparks animate even while the combo cache is idle.
        float time = System.currentTimeMillis() / 50.0f;
        float pulse = (float) (Math.sin(time * 0.16f) * 0.5f + 0.5f);
        boolean selfAhead = self >= opp;

        int leftColor = ReferenceStyle.argb(250, ReferenceStyle.BLUE);
        int rightColor = ReferenceStyle.argb(250, ReferenceStyle.RED);
        int split = x + Math.round(w * ratio);

        // ⚔ mash count above the bar, gold->blue pulse with a soft drop shadow.
        String label = "\u2694 " + self + " : " + opp;
        int lw = font.width(label);
        int labelX = x + (w - lw) / 2;
        int labelY = y - font.lineHeight - 2;
        int labelColor = ReferenceStyle.argb(255, ReferenceStyle.blend(ReferenceStyle.GOLD, ReferenceStyle.BLUE, pulse));
        gfx.drawString(font, label, labelX + 1, labelY + 1, ReferenceStyle.argb(150, 0x000000), false);
        gfx.drawString(font, label, labelX, labelY, labelColor, false);

        // Recessed track: dark outer border, body fill, top highlight + bottom shadow (domain-clash look).
        gfx.fill(x - 2, y - 3, x + w + 2, y + h + 3, ReferenceStyle.argb(226, 0x020409));
        gfx.fill(x, y, x + w, y + h, ReferenceStyle.argb(221, 0x172033));
        gfx.fill(x, y, split, y + h, leftColor);
        gfx.fill(split, y, x + w, y + h, rightColor);
        gfx.fill(x, y, x + w, y + 2, ReferenceStyle.argb(85, 0xFFFFFF));
        gfx.fill(x, y + h - 2, x + w, y + h, ReferenceStyle.argb(51, 0x000000));

        // Center reference tick.
        int mid = x + w / 2;
        gfx.fill(mid, y - 5, mid + 1, y + h + 5, ReferenceStyle.argb(170, ReferenceStyle.TEXT_MID));

        // Animated shine sweeping each pressure half in opposite directions.
        int shineX = x + Math.floorMod((int) (time * 3.2f), Math.max(1, w + 42)) - 21;
        gfx.fill(Math.max(x, shineX), y, Math.min(split, shineX + 18), y + h, ReferenceStyle.argb(50, 0xFFFFFF));
        int enemyShineX = x + w - Math.floorMod((int) (time * 3.2f), Math.max(1, w + 42)) + 3;
        gfx.fill(Math.max(split, enemyShineX - 18), y, Math.min(x + w, enemyShineX), y + h,
                ReferenceStyle.argb(43, 0xFFFFFF));

        // Glowing multi-layer gold split marker (clamped to stay inside the bar).
        int markerX = Math.max(x + 2, Math.min(x + w - 2, split));
        gfx.fill(markerX - 5, y - 5, markerX + 6, y + h + 5, ReferenceStyle.argb(181, 0x120D03));
        gfx.fill(markerX - 4, y - 4, markerX + 5, y + h + 4, ReferenceStyle.argb(250, ReferenceStyle.GOLD));
        gfx.fill(markerX - 3, y - 3, markerX + 4, y + h + 3, ReferenceStyle.argb(189, 0xFFF7C2));
        gfx.fill(markerX - 2, y - 2, markerX + 3, y + h + 2,
                ReferenceStyle.argb(77, selfAhead ? ReferenceStyle.BLUE : ReferenceStyle.RED));

        // Sparks pulsing around the marker.
        for (int i = 0; i < 8; i++) {
            int offset = Math.floorMod((int) (time * (i + 3)) + i * 13, 42) - 21;
            int px = markerX + offset;
            int py = y - 5 + (i % 3) * Math.max(2, (h + 2) / 3);
            gfx.fill(px, py, px + 2, py + 1, ReferenceStyle.argb(132, i % 2 == 0 ? ReferenceStyle.BLUE : ReferenceStyle.RED));
        }

        // Remaining-window drain underline (gold), alpha breathing with the pulse.
        float timeRatio = ClientMartialCache.clashWindowTicks <= 0
                ? 0.0f
                : (float) ClientMartialCache.clashRemainingTicks / (float) ClientMartialCache.clashWindowTicks;
        int tw = Math.round(w * Math.max(0.0f, Math.min(1.0f, timeRatio)));
        gfx.fill(x, y + h + 4, x + w, y + h + 5, ReferenceStyle.argb(60, 0x000000));
        if (tw > 0) {
            gfx.fill(x, y + h + 4, x + tw, y + h + 5, ReferenceStyle.argb(150 + (int) (pulse * 80.0f), ReferenceStyle.GOLD));
        }
    }

    /** Draws the Combo_Counter "xN" with its own pulse, shake, bob, and hit-pop motion. */
    private static void drawCounter(GuiGraphics gfx, Font font, UiLayout.PanelRect box, int hits, float scale,
                                    int rgb, int alpha, long now) {
        String text = "x" + ComboDisplay.comboCounterValue(hits);
        int cx = box.x() + box.w() / 2;
        int topY = box.y() + 3;
        int width = font.width(text);
        float comboPower = Math.max(0.0f, Math.min(1.0f, (float)hits / 16.0f));
        float hitImpulse = Math.max(0.0f, scale - 1.0f);
        float breath = (float)Math.sin(now * 0.012D + hits * 0.55D);
        float wobble = (float)Math.sin(now * 0.021D + hits * 0.91D);
        float shakeAmp = hitImpulse * (4.2f + comboPower * 2.0f);
        float offsetX = (float)Math.sin(now * 0.064D + hits * 1.7D) * shakeAmp + wobble * (0.7f + comboPower * 0.9f);
        float offsetY = (float)Math.cos(now * 0.058D + hits * 1.2D) * shakeAmp * 0.45f + breath * 0.9f;
        float rotation = (float)Math.sin(now * 0.032D + hits * 0.8D) * (2.2f + comboPower * 2.0f) + hitImpulse * 3.0f;
        float finalScale = 1.36f + comboPower * 0.10f + breath * 0.055f + hitImpulse * 0.58f;
        int glowAlpha = Math.min(alpha, Math.max(0, alpha / 2 + Math.round((0.25f + comboPower * 0.4f + hitImpulse * 0.35f) * 100.0f)));
        gfx.pose().pushPose();
        gfx.pose().translate(cx + offsetX, topY + offsetY, 0.0f);
        gfx.pose().mulPose(Axis.ZP.rotationDegrees(rotation));
        gfx.pose().scale(finalScale, finalScale, 1.0f);
        gfx.drawString(font, text, -width / 2 + 2, 2, ReferenceStyle.argb(Math.max(0, alpha / 2), 0x000000), false);
        gfx.drawString(font, text, -width / 2 - 1, -1, ReferenceStyle.argb(glowAlpha,
                ReferenceStyle.blend(rgb, 0xFF7A1A, 0.18f)), false);
        gfx.drawString(font, text, -width / 2 + 1, 1, ReferenceStyle.argb(glowAlpha / 2,
                ReferenceStyle.blend(rgb, 0x000000, 0.38f)), false);
        gfx.drawString(font, text, -width / 2, 0, ReferenceStyle.argb(alpha, rgb), true);
        gfx.pose().popPose();
    }

    /** Draws the one combined combo timing / grab / beatdown bar. */
    private static void drawCombinedBar(GuiGraphics gfx, UiLayout.PanelRect box, int state, int hits,
                                        long now, int alpha) {
        int x = box.x() + 5;
        int y = box.y() + box.h() - 16;
        int w = box.w() - 10;
        int rgb = combinedBarColor(state, hits);
        float ratio = combinedBarRatio(state);
        drawBarTrack(gfx, x, y, w, BAR_H, ratio, rgb, alpha, now);
    }

    private static void drawBarTrack(GuiGraphics gfx, int x, int y, int w, int h, float ratio, int rgb,
                                     int alpha, long now) {
        if (w <= 0 || h <= 0 || alpha <= 0) {
            return;
        }
        float clamped = Math.max(0.0f, Math.min(1.0f, ratio));
        gfx.fill(x - 1, y - 1, x + w + 1, y + h + 1, ReferenceStyle.argb(Math.min(190, alpha), 0x020409));
        ReferenceStyle.fillVerticalGradient(gfx, x, y, x + w, y + h,
                ReferenceStyle.argb(Math.min(150, alpha), 0x172033),
                ReferenceStyle.argb(Math.min(120, alpha), 0x060A14));
        int filled = Math.round(w * clamped);
        if (filled > 0) {
            ReferenceStyle.fillVerticalGradient(gfx, x, y, x + filled, y + h,
                    ReferenceStyle.argb(Math.min(245, alpha), barHighlight(rgb)),
                    ReferenceStyle.argb(Math.min(235, alpha), ReferenceStyle.blend(rgb, 0x02040A, 0.45f)));
            gfx.fill(x, y, x + filled, y + 1, ReferenceStyle.argb(Math.min(90, alpha), barHighlight(rgb)));
        }
        gfx.fill(x, y, x + w, y + 1, ReferenceStyle.argb(Math.min(120, alpha), rgb));
        gfx.fill(x, y + h - 1, x + w, y + h, ReferenceStyle.argb(Math.min(95, alpha), 0x000000));

        long tick = now / 50L;
        int edge = x + filled;
        if (filled > 1 && edge <= x + w) {
            int pulse = (int)(60.0 + (Math.sin(tick * 0.42) * 0.5 + 0.5) * 90.0);
            gfx.fill(edge - 1, y - 2, edge + 1, y + h + 2, ReferenceStyle.argb(Math.min(alpha, pulse), rgb));
        }
        for (int i = 0; i < 5; i++) {
            int px = x + Math.floorMod((int)(tick * (i + 2L)) + i * 17, Math.max(1, w));
            if (px > x + filled || filled <= 0) {
                continue;
            }
            int py = y - 3 + (i % 3) * Math.max(1, h / 2);
            gfx.fill(px, py, px + 1, py + 1, ReferenceStyle.argb(Math.min(150, alpha), i % 2 == 0 ? rgb : ReferenceStyle.GOLD));
        }
        drawThinBlackBorder(gfx, x - 1, y - 1, w + 2, h + 2, Math.min(220, alpha));
    }

    private static int barHighlight(int rgb) {
        if (rgb == ComboDisplay.COLOR_GRAB_BAR || rgb == ComboDisplay.COLOR_BEATDOWN_BAR) {
            return ReferenceStyle.blend(rgb, 0xFFFFFF, 0.10f);
        }
        return ReferenceStyle.blend(rgb, 0xFFF1A8, 0.16f);
    }

    private static void drawThinBlackBorder(GuiGraphics gfx, int x, int y, int w, int h, int alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0) {
            return;
        }
        int color = ReferenceStyle.argb(alpha, 0x000000);
        gfx.fill(x, y, x + w, y + 1, color);
        gfx.fill(x, y + h - 1, x + w, y + h, color);
        gfx.fill(x, y, x + 1, y + h, color);
        gfx.fill(x + w - 1, y, x + w, y + h, color);
    }

    private static int combinedBarColor(int state, int hits) {
        return ComboDisplay.stateAccent(state, hits);
    }

    private static float combinedBarRatio(int state) {
        if (state == ComboDisplay.STATE_GRAB_STARTUP || state == ComboDisplay.STATE_GRAB_HOLD) {
            return ComboDisplay.grabProgress(ClientMartialCache.grabTicks, ClientMartialCache.grabMax);
        }
        if (state == ComboDisplay.STATE_BEATDOWN
                || state == ComboDisplay.STATE_BEATDOWN_FINISHER
                || state == ComboDisplay.STATE_COUNTER_BEATDOWN) {
            return ComboDisplay.beatdownProgress(ClientMartialCache.beatdownHits, ClientMartialCache.beatdownMax);
        }
        if (state == ComboDisplay.STATE_RECOVERY) {
            return 1.0f - ratio(ClientMartialCache.recoveryTimer, ClientMartialCache.recoveryMax);
        }
        return ComboDisplay.comboTimeRemaining(ClientMartialCache.decayTimer, ClientMartialCache.comboWindow);
    }

    private static float ratio(int numerator, int denominator) {
        float value = (float)Math.max(0, numerator) / (float)Math.max(1, denominator);
        if (value < 0.0f) {
            return 0.0f;
        }
        if (value > 1.0f) {
            return 1.0f;
        }
        return value;
    }

    /**
     * Draws the Dodge_Feedback flash as a thin border around the box. A Perfect_Dodge takes precedence
     * (distinct color/duration); otherwise a normal dodge flash is drawn while its window is open.
     */
    private static void drawFlash(GuiGraphics gfx, UiLayout.PanelRect box, long now) {
        int rgb;
        float intensity;
        if (DodgeFeedback.isPerfectFeedbackActive(now)) {
            rgb = DodgeFeedback.PERFECT_COLOR;
            intensity = DodgeFeedback.perfectFeedbackIntensity(now);
        } else if (DodgeFeedback.isDodgeFeedbackActive(now)) {
            rgb = DodgeFeedback.DODGE_COLOR;
            intensity = DodgeFeedback.dodgeFeedbackIntensity(now);
        } else {
            return;
        }
        int a = alpha(intensity);
        if (a <= 0) {
            return;
        }
        int x = box.x();
        int y = box.y();
        int w = box.w();
        int h = box.h();
        int color = ReferenceStyle.argb(a, rgb);
        gfx.fill(x - 1, y - 1, x + w + 1, y, color);
        gfx.fill(x - 1, y + h, x + w + 1, y + h + 1, color);
        gfx.fill(x - 1, y, x, y + h, color);
        gfx.fill(x + w, y, x + w + 1, y + h, color);
    }

    /** Clears all animation tracking so the next combo starts cleanly. */
    private void resetAnimations() {
        lastHits = 0;
        lastColor = ComboDisplay.COLOR_BUILDING;
        wasActive = false;
        popStartMs = -1L;
        milestoneStartMs = -1L;
        milestoneFromColor = ComboDisplay.COLOR_BUILDING;
    }

    /** Converts a {@code [0,1]} alpha into a clamped 0..255 channel. */
    private static int alpha(float a) {
        return Math.max(0, Math.min(255, Math.round(a * 255.0f)));
    }
}
