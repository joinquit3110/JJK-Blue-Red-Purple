package net.mcreator.jujutsucraft.addon.ui;

/**
 * Client-side Combo_Animation_Settings: three independent on/off flags for the Combo_HUD effects
 * (Combo_Hit_Animation, Milestone_Transition, Combo_Decay_Animation), per Req 4.15.
 *
 * <p>This is a tiny mutable holder so {@link ComboHudOverlay} can read the current flag state without
 * depending on a concrete client-options class. All three flags default to <b>enabled</b>; the client
 * option that lets the player toggle them is wired separately (task 17.1) via the setters here, so the
 * overlay keeps working (effects on) until then.</p>
 *
 * <p>When a flag is disabled, the pure {@link ComboAnimations} helpers resolve instantly to their end
 * state, so the Combo_HUD updates immediately with no animation (Req 4.15).</p>
 */
public final class ComboAnimationSettings {

    private static volatile boolean hitPop = true;
    private static volatile boolean milestone = true;
    private static volatile boolean decay = true;

    private ComboAnimationSettings() {
    }

    /** @return whether the Combo_Hit_Animation (pop/scale-punch) is enabled. */
    public static boolean hitPopEnabled() {
        return hitPop;
    }

    /** @return whether the Milestone_Transition (color tween) is enabled. */
    public static boolean milestoneEnabled() {
        return milestone;
    }

    /** @return whether the Combo_Decay_Animation (fade-out) is enabled. */
    public static boolean decayEnabled() {
        return decay;
    }

    /** Enables/disables the Combo_Hit_Animation (wired by the client option in task 17.1). */
    public static void setHitPopEnabled(boolean enabled) {
        hitPop = enabled;
    }

    /** Enables/disables the Milestone_Transition (wired by the client option in task 17.1). */
    public static void setMilestoneEnabled(boolean enabled) {
        milestone = enabled;
    }

    /** Enables/disables the Combo_Decay_Animation (wired by the client option in task 17.1). */
    public static void setDecayEnabled(boolean enabled) {
        decay = enabled;
    }

    /** Restores all three flags to their enabled default (test/utility hook). */
    public static void resetDefaults() {
        hitPop = true;
        milestone = true;
        decay = true;
    }
}
