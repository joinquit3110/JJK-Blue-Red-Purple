package net.mcreator.jujutsucraft.addon.ui;

/**
 * Pure presentation logic for the Combo_HUD that does not depend on {@code Minecraft} / {@code GuiGraphics}
 * directly. It computes the color by combo hit count, separates grab/beatdown hit counts from the "xN"
 * value, and exposes progress ratios in {@code [0,1]} for the single combined combo/grab/beatdown HUD bar.
 *
 * <p>Every denominator uses {@link Math#max(int, int)} with 1 to avoid divide-by-zero / NaN / Infinity.</p>
 */
public final class ComboDisplay {

    /** Combo_Counter base heat: deep saturated red. */
    public static final int COLOR_BUILDING = 0xC90B12;
    /** Combo_Counter mid heat: red-orange, visibly distinct from low hits. */
    public static final int COLOR_RISING = 0xF04A1C;
    /** Combo_Counter knockback heat: orange-gold. */
    public static final int COLOR_KNOCKBACK = 0xFF9F1C;
    /** Combo_Counter beatdown heat: bright gold-white. */
    public static final int COLOR_BEATDOWN = 0xFFE866;

    /** Normal combo timing bar fallback. Active light-chain bars use {@link #comboColor(int)}. */
    public static final int COLOR_COMBO_BAR = COLOR_BUILDING;
    /** Grab timing bar: yellow/gold. */
    public static final int COLOR_GRAB_BAR = 0xFBBF24;
    /** Beatdown timing bar: ocean blue. */
    public static final int COLOR_BEATDOWN_BAR = 0x12B7FF;

    /** Hit boundary where the counter leaves dark red and starts reading hot. */
    public static final int MILESTONE_RISING = 4;
    /** Hit boundary where the counter enters orange-gold knockback heat. */
    public static final int MILESTONE_KNOCKBACK = 8;
    /** Hit boundary where the counter enters bright beatdown heat. */
    public static final int MILESTONE_BEATDOWN = 12;

    // ComboState ordinals (mirror net.mcreator.jujutsucraft.addon.combat.ComboState).
    /** Ordinal of the Grab_Startup state. */
    public static final int STATE_GRAB_STARTUP = 3;
    /** Ordinal of the Grab_Hold state. */
    public static final int STATE_GRAB_HOLD = 4;
    /** Ordinal of the Beatdown state. */
    public static final int STATE_BEATDOWN = 5;
    /** Ordinal of the Beatdown_Finisher state. */
    public static final int STATE_BEATDOWN_FINISHER = 6;
    /** Ordinal of the Recovery state. */
    public static final int STATE_RECOVERY = 7;
    /** Ordinal of the Counter_Beatdown state. */
    public static final int STATE_COUNTER_BEATDOWN = 8;

    private ComboDisplay() {
    }

    /**
     * Accent color synced to the combo state, pure logic separated from {@code GuiGraphics} for direct testing.
     *
     * <p>Grab (startup/hold) -> yellow; beatdown (including finisher) -> ocean blue; recovery -> dim;
     * every other active combo state follows the current combo heat.</p>
     *
     * @param state the synced combo state ordinal
     * @param hits  the current combo hit count (used for the normal combo branch)
     * @return the RGB color code (0xRRGGBB) for the accent stripe
     */
    public static int stateAccent(int state, int hits) {
        return switch (state) {
            case STATE_GRAB_STARTUP, STATE_GRAB_HOLD -> COLOR_GRAB_BAR;
            case STATE_BEATDOWN, STATE_BEATDOWN_FINISHER, STATE_COUNTER_BEATDOWN -> COLOR_BEATDOWN_BAR;
            case STATE_RECOVERY -> ReferenceStyle.TEXT_MID;
            default -> comboColor(hits);
        };
    }

    /**
     * Combo_Counter color by hit count. The hue ramps every hit instead of jumping between three
     * near-identical reds, so high combo values read hotter immediately in combat.
     *
     * @param hits the current combo hit count
     * @return the RGB color code (0xRRGGBB)
     */
    public static int comboColor(int hits) {
        int clamped = Math.max(0, hits);
        if (clamped >= MILESTONE_BEATDOWN) {
            return COLOR_BEATDOWN;
        }
        if (clamped >= MILESTONE_KNOCKBACK) {
            return blendRgb(COLOR_KNOCKBACK, COLOR_BEATDOWN,
                    (clamped - MILESTONE_KNOCKBACK) / (float)(MILESTONE_BEATDOWN - MILESTONE_KNOCKBACK));
        }
        if (clamped >= MILESTONE_RISING) {
            return blendRgb(COLOR_RISING, COLOR_KNOCKBACK,
                    (clamped - MILESTONE_RISING) / (float)(MILESTONE_KNOCKBACK - MILESTONE_RISING));
        }
        return blendRgb(COLOR_BUILDING, COLOR_RISING,
                clamped / (float)Math.max(1, MILESTONE_RISING));
    }

    /**
     * The displayed "xN" value = exactly the synced combo hits (does NOT add grab/beatdown hits).
     *
     * @param comboHits the combo hit count from the cache
     * @return the xN value, equal to {@code comboHits}
     */
    public static int comboCounterValue(int comboHits) {
        return comboHits;
    }

    /**
     * Grab hit count displayed separately from the Combo_Counter.
     *
     * @param grabHits the grab hit count from the cache
     * @return exactly {@code grabHits}
     */
    public static int grabHitsDisplay(int grabHits) {
        return grabHits;
    }

    /**
     * Beatdown hit count displayed separately from the Combo_Counter.
     *
     * @param beatdownHits the beatdown hit count from the cache
     * @return exactly {@code beatdownHits}
     */
    public static int beatdownHitsDisplay(int beatdownHits) {
        return beatdownHits;
    }

    /**
     * Ratio of the Combo_Time_Bar remaining before decay, clamped into {@code [0,1]}.
     *
     * @param decayTimer the elapsed ticks since the last combo hit
     * @param comboWindow the total combo window (ticks)
     * @return the ratio {@code (comboWindow - decayTimer) / comboWindow} clamped into {@code [0,1]}
     */
    public static float comboTimeRemaining(int decayTimer, int comboWindow) {
        return ratio(Math.max(0, comboWindow - decayTimer), comboWindow);
    }

    /**
     * Ratio of the Grab_Bar, clamped into {@code [0,1]}, computed independently from the grab field pair.
     *
     * @param grabTicks the current grab tick count
     * @param grabMax the total grab duration (ticks)
     * @return the ratio {@code grabTicks / grabMax} clamped into {@code [0,1]}
     */
    public static float grabProgress(int grabTicks, int grabMax) {
        return ratio(grabTicks, grabMax);
    }

    /**
     * Ratio of the Beatdown_Bar, clamped into {@code [0,1]}, computed independently from the beatdown field pair.
     *
     * @param beatdownHits the current beatdown hit count
     * @param beatdownMax the maximum total beatdown hits
     * @return the ratio {@code beatdownHits / beatdownMax} clamped into {@code [0,1]}
     */
    public static float beatdownProgress(int beatdownHits, int beatdownMax) {
        return ratio(beatdownHits, beatdownMax);
    }

    /**
     * Ratio {@code numerator / denominator} clamped into {@code [0,1]}. The denominator uses
     * {@code Math.max(1, denominator)} to avoid divide-by-zero / NaN / Infinity; a negative numerator clamps to 0.
     */
    private static float ratio(int numerator, int denominator) {
        int safeDenominator = Math.max(1, denominator);
        float value = (float) numerator / (float) safeDenominator;
        if (value < 0.0f) {
            return 0.0f;
        }
        if (value > 1.0f) {
            return 1.0f;
        }
        return value;
    }

    private static int blendRgb(int from, int to, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int fr = (from >> 16) & 0xFF;
        int fg = (from >> 8) & 0xFF;
        int fb = from & 0xFF;
        int tr = (to >> 16) & 0xFF;
        int tg = (to >> 8) & 0xFF;
        int tb = to & 0xFF;
        int r = Math.round(fr + (tr - fr) * t);
        int g = Math.round(fg + (tg - fg) * t);
        int b = Math.round(fb + (tb - fb) * t);
        return (r << 16) | (g << 8) | b;
    }
}
