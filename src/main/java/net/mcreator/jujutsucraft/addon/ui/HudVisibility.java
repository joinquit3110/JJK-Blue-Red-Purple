package net.mcreator.jujutsucraft.addon.ui;

/**
 * Pure visibility predicates that decide whether a HUD/Screen (or an individual Thin_Line_Indicator
 * within the Combo_HUD) is shown, based on the gamerule state and the already-synced cache data.
 *
 * <p>The presentation logic is kept separate from the render calls. Every overlay/screen consumes these
 * predicates and returns early when they return {@code false}. The per-line predicates encode the
 * Thin_Line_Indicator convention: each bar only appears when its corresponding value/state is present and
 * disappears otherwise.
 */
public final class HudVisibility {

    private HudVisibility() {
        // utility class - no instances
    }

    /**
     * The Combo_HUD is shown when: the combo HUD gamerule is on AND a combo is active AND the cache is fresh.
     *
     * <p>"A combo is active" is derived from the combo state ({@code state > 0}) or having at least one hit
     * ({@code hits > 0}). If the cache is not/no longer fresh ({@code cacheFresh == false}) it is not shown,
     * to avoid drawing stale data.
     *
     * @param comboHudGameruleEnabled whether the combo HUD gamerule is on
     * @param state the current synced combo state (>0 means inside an active state)
     * @param hits the current synced combo hit count
     * @param cacheFresh whether the combo cache is fresh (just synced)
     * @return {@code true} if and only if all of the above conditions hold
     */
    public static boolean comboHudVisible(boolean comboHudGameruleEnabled, int state, int hits,
                                          boolean cacheFresh) {
        return comboHudGameruleEnabled && cacheFresh && (state > 0 || hits > 0);
    }

    /**
     * The Quest_UI opens/shows content when: the quest system is on.
     *
     * <p>When the Quest_System gamerule is off -> the Quest_UI is fully hidden (cannot open / shows no content).
     *
     * @param questGameruleEnabled whether the quest system gamerule is on
     * @return {@code true} if and only if {@code questGameruleEnabled}
     */
    public static boolean questUiVisible(boolean questGameruleEnabled) {
        return questGameruleEnabled;
    }

    // ---------------------------------------------------------------------------------------------
    // Per-line Thin_Line_Indicator predicates (Req 4.4-4.8, 6.1, 6.6).
    // Each predicate decides one bar independently: shown only when its value/state is present.
    // ---------------------------------------------------------------------------------------------

    /**
     * The Combo_Time_Bar is shown when the combo is active, and hidden when the combo ends.
     *
     * <p>This mirrors the "combo active" condition used by {@link #comboHudVisible} (state {@code > 0} or
     * hits {@code > 0}); the caller passes the already-computed {@code comboActive} flag so the predicate
     * stays a single source of truth for "the combo is currently running".
     *
     * @param comboActive whether the combo is currently active
     * @return {@code true} if and only if {@code comboActive}
     */
    public static boolean comboTimeBarVisible(boolean comboActive) {
        return comboActive;
    }

    /**
     * The Grab_Bar is shown when and only when the player is in a Grab state.
     *
     * @param state the current synced combo state
     * @return {@code true} if and only if {@code state} is {@link ComboDisplay#STATE_GRAB_STARTUP} or
     *         {@link ComboDisplay#STATE_GRAB_HOLD}
     */
    public static boolean grabBarVisible(int state) {
        return state == ComboDisplay.STATE_GRAB_STARTUP || state == ComboDisplay.STATE_GRAB_HOLD;
    }

    /**
     * The Beatdown_Bar is shown when and only when the player is in a Beatdown state.
     *
     * @param state the current synced combo state
     * @return {@code true} if and only if {@code state} is a normal or counter beatdown state.
     */
    public static boolean beatdownBarVisible(int state) {
        return state == ComboDisplay.STATE_BEATDOWN
                || state == ComboDisplay.STATE_BEATDOWN_FINISHER
                || state == ComboDisplay.STATE_COUNTER_BEATDOWN;
    }

    /**
     * The Dodge_Cooldown_Line (blue thin line integrated into the Combo_HUD) is shown when and only when the
     * dodge system gamerule is enabled AND a cooldown is actually in progress.
     *
     * <p>It is hidden when the gamerule is off, when no cooldown data is available yet
     * ({@code cooldownMax <= 0} - safe degrade until Spec1 surfaces the data), or when the dodge is ready
     * again ({@code cooldownRemaining <= 0}).
     *
     * @param dodgeGameruleEnabled whether the Omnidirectional_Dodge system gamerule is on
     * @param cooldownRemaining the synced remaining cooldown
     * @param cooldownMax the synced maximum cooldown
     * @return {@code true} if and only if {@code dodgeGameruleEnabled && cooldownMax > 0 && cooldownRemaining > 0}
     */
    public static boolean dodgeCooldownLineVisible(boolean dodgeGameruleEnabled, int cooldownRemaining,
                                                   int cooldownMax) {
        return dodgeGameruleEnabled && cooldownMax > 0 && cooldownRemaining > 0;
    }

    /**
     * The dodge indicator visibility predicate.
     *
     * @param dodgeGameruleEnabled whether the dodge system gamerule is on
     * @return {@code true} if and only if {@code dodgeGameruleEnabled}
     * @deprecated The standalone dodge overlay (Dodge_Cooldown_Indicator + Stamina_Indicator) has been
     *             removed. Dodge cooldown is now surfaced as the Dodge_Cooldown_Line inside the Combo_HUD via
     *             {@link #dodgeCooldownLineVisible(boolean, int, int)}; Cursed Energy is read from the base
     *             mod's existing bar instead of a dedicated Stamina_Indicator.
     */
    @Deprecated
    public static boolean dodgeHudVisible(boolean dodgeGameruleEnabled) {
        return dodgeGameruleEnabled;
    }
}
