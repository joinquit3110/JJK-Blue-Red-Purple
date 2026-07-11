package net.mcreator.jujutsucraft.addon.combat;

/**
 * Tracks the current combo phase for a player or entity during physical combat.
 * Stored in PersistentData via NBT keys prefixed with {@code jjkbrp_combo_}.
 */
public enum ComboState {
    /** No active combo. */
    IDLE,
    /** Light-hit chain phase (jab/cross/hook cycle). */
    LIGHT_CHAIN,
    /** Heavy finisher wind-up after a successful light chain. */
    HEAVY_FINISHER,
    /** Grab initiation - entity lunges forward to grab the target. */
    GRAB_STARTUP,
    /** Grab connected - target is locked in place. */
    GRAB_HOLD,
    /** Beatdown flurry while holding the grabbed target. */
    BEATDOWN,
    /** Beatdown finisher slam / throw. */
    BEATDOWN_FINISHER,
    /** Recovery cooldown after any combo or beatdown ends. */
    RECOVERY,
    /** Beatdown-style melee counter route started only by perfect guard/parry. */
    COUNTER_BEATDOWN,
    /** Grab knockback throw wind-up: animation plays before damage/launch resolves. */
    GRAB_THROW;

    private static final ComboState[] VALUES = values();

    public static ComboState fromOrdinal(int ordinal) {
        if (ordinal < 0 || ordinal >= VALUES.length) return IDLE;
        return VALUES[ordinal];
    }
}
