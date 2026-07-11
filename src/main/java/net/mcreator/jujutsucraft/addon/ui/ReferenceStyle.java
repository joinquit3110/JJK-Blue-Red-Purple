package net.mcreator.jujutsucraft.addon.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Centralized Reference_Style for every new martial UI screen and HUD overlay.
 *
 * <p>This class is the single source of truth for the visual + audio language shared by
 * {@code DomainMasteryScreen} (Domain_Mastery_UI) and {@code AddonGameRulesScreen} (Gamerule_UI).
 * The color palette, gradient/panel/pill draw routines, the fit-text helper and the
 * {@link #argb(int, int)} packer are extracted verbatim from those two screens so that
 * {@code MartialTrainingScreen}, {@code QuestScreen}, {@code ComboHudOverlay} and
 * {@code DodgeHudOverlay} all render with an identical look and emit consistent
 * open/hover/select/lock UI sounds without inventing a new style.</p>
 *
 * <p>Unlike the pure logic helpers in this package, {@code ReferenceStyle} is the dedicated
 * presentation helper: it deliberately depends on {@code GuiGraphics}/{@code Font}/{@code Minecraft}
 * because its whole purpose is to draw and play sounds. Visibility/layout/milestone decisions stay in
 * the sibling pure classes ({@link UiLayout}, {@code HudVisibility}, {@code ComboDisplay}, ...).</p>
 */
public final class ReferenceStyle {

    private ReferenceStyle() {
    }

    // ===== COLOR PALETTE (mirrors DomainMasteryScreen UI_* and AddonGameRulesScreen COLOR_*) =====
    /** Top color of the main panel background gradient. */
    public static final int PANEL_TOP = 0x09111F;
    /** Bottom color of the main panel background gradient. */
    public static final int PANEL_BOTTOM = 0x03050D;
    /** Top color of the header strip gradient. */
    public static final int HEADER_TOP = 0x141D34;
    /** Bottom color of the header strip gradient. */
    public static final int HEADER_BOTTOM = 0x07101F;
    /** Base row color. */
    public static final int ROW = 0x101827;
    /** Hovered row color. */
    public static final int ROW_HOVER = 0x172238;
    /** Primary bright text color. */
    public static final int TEXT = 0xEAF2FF;
    /** Secondary (mid) text color. */
    public static final int TEXT_MID = 0x9CAFC6;
    /** Low-contrast (dim) text color. */
    public static final int TEXT_DIM = 0x5F7088;
    /** Blue accent used for top/left borders and primary highlights. */
    public static final int BLUE = 0x38BDF8;
    /** Red accent used for bottom/right borders and negative actions. */
    public static final int RED = 0xEF4444;
    /** Green accent used for positive / OK states. */
    public static final int GREEN = 0x22C55E;
    /** Gold accent used for emphasis (points, max, changed). */
    public static final int GOLD = 0xFBBF24;

    // ===== UI SOUNDS (mirror DomainMasteryScreen sound helpers) =====

    /**
     * Plays the screen-open sound, consistent with Domain_Mastery_UI.
     * Callers guard against replaying (e.g. a {@code playedOpenSound} flag) like the reference screens.
     */
    public static void playOpen() {
        playUi(() -> SoundEvents.ENCHANTMENT_TABLE_USE, 0.11f, 0.92f);
    }

    /**
     * Plays the hover sound, consistent with Domain_Mastery_UI.
     * Intended to be fired once per hover transition via the {@code lastHoveredControl} pattern.
     */
    public static void playHover() {
        playUi(() -> SoundEvents.BOOK_PAGE_TURN, 0.08f, 0.95f);
    }

    /**
     * Plays the hover sound with a small per-control pitch variation, matching
     * {@code DomainMasteryScreen.playUiHoverSound} ({@code 0.92 + (id % 7) * 0.03}).
     *
     * @param hoveredControl an identifier for the hovered control used to vary pitch
     */
    public static void playHover(int hoveredControl) {
        float pitch = 0.92f + (float) (Math.floorMod(hoveredControl, 7)) * 0.03f;
        playUi(() -> SoundEvents.BOOK_PAGE_TURN, 0.08f, pitch);
    }

    /**
     * Plays the selection/click sound, consistent with Reference_Style.
     */
    public static void playSelect() {
        playUi(() -> SoundEvents.AMETHYST_BLOCK_CHIME, 0.18f, 0.98f);
    }

    /**
     * Plays the locked-interaction sound when the player interacts with a locked control,
     * consistent with Domain_Mastery_UI.
     */
    public static void playLock() {
        playUi(() -> SoundEvents.DISPENSER_FAIL, 0.12f, 0.82f);
    }

    private static void playUi(java.util.function.Supplier<SoundEvent> eventSupplier, float volume, float pitch) {
        if (eventSupplier == null) {
            return;
        }
        // Guarded for headless / test environments where no Minecraft client or sound manager exists.
        // The SoundEvent is resolved via the supplier INSIDE the try so that even a SoundEvents
        // class-init failure (registry not bootstrapped under unit tests) is swallowed safely, matching
        // the DodgeHudOverlay.playFeedback convention.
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
            if (instance == null) {
                return;
            }
            mc.getSoundManager().play(instance);
        } catch (Throwable ignored) {
            // Sound is non-essential cosmetic feedback: never let it break UI logic (e.g. headless tests).
        }
    }

    // ===== DRAW HELPERS (extracted from DomainMasteryScreen / AddonGameRulesScreen) =====

    /**
     * Draws a Reference_Style panel: an outer blue/red glow, a vertical background gradient
     * ({@link #PANEL_TOP} to {@link #PANEL_BOTTOM}) and the signature 1px blue (top/left) +
     * red (bottom/right) borders. Mirrors {@code DomainMasteryScreen.drawPanelBackground} /
     * {@code AddonGameRulesScreen.drawPanel}.
     *
     * @param g        render context
     * @param x        panel left edge
     * @param y        panel top edge
     * @param w        panel width
     * @param h        panel height
     * @param openAnim open animation progress in {@code [0,1]} controlling alpha fade-in
     */
    public static void panel(GuiGraphics g, int x, int y, int w, int h, float openAnim) {
        float anim = Math.max(0.0f, Math.min(1.0f, openAnim));
        int a = (int) (anim * 255.0f);
        // Outer glow: blue on top, red on bottom, blue left, red right.
        g.fill(x - 2, y - 2, x + w + 2, y - 1, argb((int) (anim * 74.0f), BLUE));
        g.fill(x - 2, y + h + 1, x + w + 2, y + h + 2, argb((int) (anim * 66.0f), RED));
        g.fill(x - 2, y - 1, x - 1, y + h + 1, argb((int) (anim * 58.0f), BLUE));
        g.fill(x + w + 1, y - 1, x + w + 2, y + h + 1, argb((int) (anim * 58.0f), RED));
        // Background gradient.
        fillVerticalGradient(g, x, y, x + w, y + h, argb(a, PANEL_TOP), argb(a, PANEL_BOTTOM));
        // Header strip gradient at the top of the panel.
        int headerH = Math.max(1, Math.min(h, (int) (h * 0.18f)));
        fillVerticalGradient(g, x, y, x + w, y + headerH,
                argb((int) (anim * 248.0f), HEADER_TOP), argb((int) (anim * 238.0f), HEADER_BOTTOM));
        // 1px borders: blue top + left, red bottom + right.
        g.fill(x, y, x + w, y + 1, argb((int) (anim * 156.0f), BLUE));
        g.fill(x, y + h - 1, x + w, y + h, argb((int) (anim * 132.0f), RED));
        g.fill(x, y, x + 1, y + h, argb((int) (anim * 128.0f), BLUE));
        g.fill(x + w - 1, y, x + w, y + h, argb((int) (anim * 128.0f), RED));
    }

    /**
     * Draws a Reference_Style stat pill (label over value with a left accent strip and accent
     * top border), mirroring {@code DomainMasteryScreen.drawHeaderStatPill}.
     *
     * @param g      render context
     * @param x      pill left edge
     * @param y      pill top edge
     * @param w      pill width
     * @param h      pill height
     * @param label  small upper label text (may be trimmed to fit)
     * @param value  emphasized lower value text (may be trimmed to fit)
     * @param accent accent color for the strip/border
     */
    public static void pill(GuiGraphics g, int x, int y, int w, int h, String label, String value, int accent) {
        Font font = font();
        int innerW = Math.max(22, w - 12);
        // Outer accent halo + body gradient.
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, argb(82, accent));
        fillVerticalGradient(g, x, y, x + w, y + h, argb(238, blend(accent, 0x0B1427, 0.18f)), argb(206, 0x050812));
        // Left accent strip + top accent border.
        g.fill(x, y, x + Math.max(3, 4), y + h, argb(255, accent));
        g.fill(x, y, x + w, y + 1, argb(128, accent));
        // Text: label (mid) above, value (bright) below.
        int textX = x + 8;
        int labelY = y + 4;
        int valueY = y + h - font.lineHeight - 4;
        if (label != null) {
            g.drawString(font, fit(font, label, innerW), textX, labelY, argb(170, TEXT_MID), false);
        }
        if (value != null) {
            g.drawString(font, fit(font, value, innerW), textX, Math.max(labelY + font.lineHeight, valueY),
                    argb(255, TEXT), false);
        }
    }

    /**
     * Trims {@code text} with a trailing ellipsis so it fits within {@code maxWidth} pixels for the
     * given font. Extracted verbatim from {@code AddonGameRulesScreen.trimToWidth}.
     *
     * @param font     the font used to measure text width
     * @param text     the text to fit (may be {@code null})
     * @param maxWidth the maximum width in pixels
     * @return a string that fits within {@code maxWidth}, suffixed with {@code "..."} when truncated
     */
    public static String fit(Font font, String text, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (maxWidth <= 0 || font.width(text) <= maxWidth) {
            return maxWidth <= 0 ? "" : text;
        }
        String suffix = "...";
        int suffixW = font.width(suffix);
        String out = text;
        while (!out.isEmpty() && font.width(out) + suffixW > maxWidth) {
            out = out.substring(0, out.length() - 1);
        }
        return out.isEmpty() ? "" : out + suffix;
    }

    /**
     * Packs an alpha channel (clamped to {@code [0,255]}) with a 24-bit RGB color, exactly as the
     * reference screens' private {@code argb} helper.
     *
     * @param alpha alpha value (clamped into {@code [0,255]})
     * @param rgb   24-bit RGB color
     * @return the packed ARGB color
     */
    public static int argb(int alpha, int rgb) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    /**
     * Fills a vertical gradient from {@code topColor} to {@code bottomColor}, stepping like the
     * reference screens' {@code fillVerticalGradient} (capped at 28 bands).
     */
    public static void fillVerticalGradient(GuiGraphics g, int x1, int y1, int x2, int y2,
                                            int topColor, int bottomColor) {
        int h = y2 - y1;
        if (h <= 0 || x2 <= x1) {
            return;
        }
        int steps = Math.min(28, Math.max(1, h));
        for (int i = 0; i < steps; i++) {
            float t = steps <= 1 ? 0.0f : (float) i / (float) (steps - 1);
            int yStart = y1 + i * h / steps;
            int yEnd = y1 + (i + 1) * h / steps;
            g.fill(x1, yStart, x2, Math.max(yStart + 1, yEnd), lerpArgb(topColor, bottomColor, t));
        }
    }

    /**
     * Blends {@code foreground} over {@code background} by {@code amount} in {@code [0,1]}, matching
     * the reference screens' {@code blend} helper (RGB only).
     */
    public static int blend(int foreground, int background, float amount) {
        float clamped = Math.max(0.0f, Math.min(1.0f, amount));
        int fr = foreground >> 16 & 0xFF;
        int fg = foreground >> 8 & 0xFF;
        int fb = foreground & 0xFF;
        int br = background >> 16 & 0xFF;
        int bg = background >> 8 & 0xFF;
        int bb = background & 0xFF;
        int r = (int) (br + (fr - br) * clamped);
        int gg = (int) (bg + (fg - bg) * clamped);
        int b = (int) (bb + (fb - bb) * clamped);
        return r << 16 | gg << 8 | b;
    }

    private static int lerpArgb(int a, int b, float t) {
        float clamped = Math.max(0.0f, Math.min(1.0f, t));
        int aa = a >>> 24;
        int ar = a >> 16 & 0xFF;
        int ag = a >> 8 & 0xFF;
        int ab = a & 0xFF;
        int ba = b >>> 24;
        int br = b >> 16 & 0xFF;
        int bg = b >> 8 & 0xFF;
        int bb = b & 0xFF;
        int oa = (int) (aa + (ba - aa) * clamped);
        int or = (int) (ar + (br - ar) * clamped);
        int og = (int) (ag + (bg - ag) * clamped);
        int ob = (int) (ab + (bb - ab) * clamped);
        return oa << 24 | or << 16 | og << 8 | ob;
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }
}
