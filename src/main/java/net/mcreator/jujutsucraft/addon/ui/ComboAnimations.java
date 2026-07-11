package net.mcreator.jujutsucraft.addon.ui;

/**
 * Pure animation logic for the Combo_HUD (Combo_Hit_Animation, Milestone_Transition, Combo_Decay_Animation).
 *
 * <p>This class is intentionally free of any {@code Minecraft}/{@code GuiGraphics} dependency so the
 * "what to animate" decisions are directly unit/property testable. The screen/overlay layer only applies
 * the results (scale, color, alpha) to actual draw calls.</p>
 *
 * <p>Each effect has a configurable duration that is <em>clamped</em> into its band (pop {@code [80,200]}ms,
 * milestone {@code [150,400]}ms, decay {@code [150,500]}ms). Every function returns its boundary/end state
 * when {@code !enabled} or {@code elapsedMs <= 0} / {@code elapsedMs >= durationMs}, so a disabled effect
 * resolves instantly to its end state with no animation.</p>
 */
public final class ComboAnimations {

    /** Minimum duration (ms) of Combo_Hit_Animation (pop/scale-punch). */
    public static final long POP_MIN_MS = 80L;
    /** Maximum duration (ms) of Combo_Hit_Animation (pop/scale-punch). */
    public static final long POP_MAX_MS = 200L;

    /** Minimum duration (ms) of Milestone_Transition (color tween). */
    public static final long MILESTONE_MIN_MS = 150L;
    /** Maximum duration (ms) of Milestone_Transition (color tween). */
    public static final long MILESTONE_MAX_MS = 400L;

    /** Minimum duration (ms) of Combo_Decay_Animation (fade/slide). */
    public static final long DECAY_MIN_MS = 150L;
    /** Maximum duration (ms) of Combo_Decay_Animation (fade/slide). */
    public static final long DECAY_MAX_MS = 500L;

    /** Minimum readable alpha kept while an animation runs so the Combo_Counter stays legible. */
    public static final float MIN_READABLE = 0.35f;

    private ComboAnimations() {
    }

    /**
     * Clamp a configured pop (Combo_Hit_Animation) duration into the band {@code [POP_MIN_MS, POP_MAX_MS]}.
     *
     * @param durationMs the requested duration in milliseconds
     * @return the duration clamped into the pop band
     */
    public static long clampPopDurationMs(long durationMs) {
        return clampLong(durationMs, POP_MIN_MS, POP_MAX_MS);
    }

    /**
     * Clamp a configured milestone (Milestone_Transition) duration into {@code [MILESTONE_MIN_MS, MILESTONE_MAX_MS]}.
     *
     * @param durationMs the requested duration in milliseconds
     * @return the duration clamped into the milestone band
     */
    public static long clampMilestoneDurationMs(long durationMs) {
        return clampLong(durationMs, MILESTONE_MIN_MS, MILESTONE_MAX_MS);
    }

    /**
     * Clamp a configured decay (Combo_Decay_Animation) duration into the band {@code [DECAY_MIN_MS, DECAY_MAX_MS]}.
     *
     * @param durationMs the requested duration in milliseconds
     * @return the duration clamped into the decay band
     */
    public static long clampDecayDurationMs(long durationMs) {
        return clampLong(durationMs, DECAY_MIN_MS, DECAY_MAX_MS);
    }

    /**
     * Combo_Hit_Animation scale (pop/scale-punch). Scales the Combo_Counter up toward {@code peakScale}
     * then back down to {@code baseScale} over the duration, always ending at {@code baseScale}.
     *
     * <p>Returns {@code baseScale} when {@code !enabled}, {@code elapsedMs <= 0}, or
     * {@code elapsedMs >= durationMs}. For {@code 0 < elapsedMs < durationMs} with {@code enabled}, the
     * returned scale lies within {@code [baseScale, peakScale]} (a smooth half-sine pop), so the effect
     * always begins and ends at {@code baseScale}.</p>
     *
     * @param elapsedMs  milliseconds elapsed since the pop started
     * @param durationMs the (clamped) pop duration in milliseconds
     * @param peakScale  the peak scale factor at the apex of the pop
     * @param baseScale  the base (resting) scale factor
     * @param enabled    whether Combo_Hit_Animation is enabled (Combo_Animation_Settings)
     * @return the scale factor to apply to the Combo_Counter
     */
    public static float hitPopScale(long elapsedMs, long durationMs, float peakScale, float baseScale, boolean enabled) {
        if (!enabled || durationMs <= 0L || elapsedMs <= 0L || elapsedMs >= durationMs) {
            return baseScale;
        }
        double t = (double) elapsedMs / (double) durationMs;
        // Half-sine pop curve: 0 at t=0, 1 at t=0.5, 0 at t=1 -> value within [baseScale, peakScale].
        double pop = Math.sin(Math.PI * t);
        return (float) (baseScale + (peakScale - baseScale) * pop);
    }

    /**
     * Milestone_Transition color tween. Interpolates each RGB channel from {@code fromColor} to
     * {@code toColor} over the duration, ending exactly at {@code toColor}.
     *
     * <p>Returns {@code toColor} when {@code !enabled} or {@code elapsedMs >= durationMs}. For
     * {@code 0 <= elapsedMs < durationMs} with {@code enabled}, each channel lies between the corresponding
     * channel of {@code fromColor} and {@code toColor}, so the effect always ends exactly at {@code toColor}
     * and a disabled effect switches color instantly.</p>
     *
     * @param fromColor  the starting RGB color (0xRRGGBB)
     * @param toColor    the target milestone RGB color (0xRRGGBB)
     * @param elapsedMs  milliseconds elapsed since the transition started
     * @param durationMs the (clamped) milestone duration in milliseconds
     * @param enabled    whether Milestone_Transition is enabled (Combo_Animation_Settings)
     * @return the interpolated RGB color (0xRRGGBB)
     */
    public static int milestoneColor(int fromColor, int toColor, long elapsedMs, long durationMs, boolean enabled) {
        if (!enabled || durationMs <= 0L || elapsedMs >= durationMs) {
            return toColor;
        }
        double t = elapsedMs <= 0L ? 0.0 : (double) elapsedMs / (double) durationMs;
        int fr = (fromColor >> 16) & 0xFF;
        int fg = (fromColor >> 8) & 0xFF;
        int fb = fromColor & 0xFF;
        int tr = (toColor >> 16) & 0xFF;
        int tg = (toColor >> 8) & 0xFF;
        int tb = toColor & 0xFF;
        int r = lerpChannel(fr, tr, t);
        int g = lerpChannel(fg, tg, t);
        int b = lerpChannel(fb, tb, t);
        return (r << 16) | (g << 8) | b;
    }

    /**
     * Combo_Decay_Animation alpha (fade-out). Fades from fully opaque to fully hidden over the duration,
     * ending at {@code 0.0} (every Combo_HUD component hidden).
     *
     * <p>Returns {@code 0.0} when {@code !enabled} or {@code elapsedMs >= durationMs}. For
     * {@code 0 <= elapsedMs < durationMs} with {@code enabled}, the alpha is {@code 1 - t} (in {@code [0,1]},
     * monotonically non-increasing with {@code elapsedMs}), so the effect always ends hidden and a disabled
     * effect hides instantly.</p>
     *
     * @param elapsedMs  milliseconds elapsed since the decay started
     * @param durationMs the (clamped) decay duration in milliseconds
     * @param enabled    whether Combo_Decay_Animation is enabled (Combo_Animation_Settings)
     * @return the fade alpha in {@code [0,1]}
     */
    public static float decayAlpha(long elapsedMs, long durationMs, boolean enabled) {
        if (!enabled || durationMs <= 0L || elapsedMs >= durationMs) {
            return 0.0f;
        }
        if (elapsedMs <= 0L) {
            return 1.0f;
        }
        double t = (double) elapsedMs / (double) durationMs;
        float alpha = (float) (1.0 - t);
        if (alpha < 0.0f) {
            return 0.0f;
        }
        if (alpha > 1.0f) {
            return 1.0f;
        }
        return alpha;
    }

    /**
     * Clamp a display alpha so the Combo_Counter stays readable while an animation runs (Req 4.14).
     * The result is kept at or above {@link #MIN_READABLE} and within {@code [MIN_READABLE, 1]}.
     *
     * @param rawAlpha the raw (possibly low) alpha
     * @return the clamped, readable alpha in {@code [MIN_READABLE, 1]}
     */
    public static float readableAlpha(float rawAlpha) {
        if (rawAlpha < MIN_READABLE) {
            return MIN_READABLE;
        }
        if (rawAlpha > 1.0f) {
            return 1.0f;
        }
        return rawAlpha;
    }

    /** Linear interpolation of one 0..255 color channel; the result is clamped into {@code [0,255]}. */
    private static int lerpChannel(int from, int to, double t) {
        double value = from + (to - from) * t;
        int rounded = (int) Math.round(value);
        if (rounded < 0) {
            return 0;
        }
        if (rounded > 255) {
            return 255;
        }
        return rounded;
    }

    /** Clamp a long into {@code [min, max]}. */
    private static long clampLong(long value, long min, long max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
