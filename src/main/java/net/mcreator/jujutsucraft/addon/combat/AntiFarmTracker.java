package net.mcreator.jujutsucraft.addon.combat;

/**
 * Pure logic deciding whether XP should be granted for a repeated action against the
 * same source, plus a stable key generator for the per-(source, action) last-grant map.
 *
 * <p>This class holds no Minecraft world state. The actual last-tick map lives in the
 * player's PersistentData under {@code jjkbrp_xp_lastgrant}; the decision here is a pure
 * function.</p>
 *
 * <p>Applied uniformly to attack XP and defensive XP.
 */
public final class AntiFarmTracker {

    private AntiFarmTracker() {}

    /**
     * Should XP be granted? Returns {@code true} if and only if XP has never been granted
     * for this {@code (sourceId, action)} pair ({@code lastGrantTick < 0}) or the
     * Anti_Farm_Cooldown has fully elapsed.
     *
     * <p>For any {@code now} in the window {@code [lastGrantTick, lastGrantTick + cooldownTicks)}
     * this returns {@code false}.
     *
     * @param lastGrantTick tick of the most recent grant for {@code (sourceId, action)};
     *                      negative if no grant has ever occurred
     * @param now           current tick ({@code >= 0})
     * @param cooldownTicks Anti_Farm_Cooldown ({@code >= 0})
     * @return {@code true} when granting is allowed
     */
    public static boolean shouldGrant(long lastGrantTick, long now, long cooldownTicks) {
        if (lastGrantTick < 0L) {
            return true;
        }
        return now - lastGrantTick >= cooldownTicks;
    }

    /**
     * Stable NBT key for the {@code (sourceId, action)} pair. Combines the source id and the
     * action name into a deterministic hash so the persisted map stays compact regardless of
     * how long the raw {@code sourceId} (e.g. a UUID string) is.
     *
     * <p>The mapping is deterministic: the same inputs always produce the same key, and the
     * key is stable across JVM runs (it does not rely on identity hashing).
     *
     * @param sourceId source identifier (target UUID for attacks, attacker UUID for defense);
     *                 a {@code null} value is treated as the empty string
     * @param action   the XP action classification
     * @return a compact, stable hash key
     */
    public static String trackerKey(String sourceId, XpBalance.Action action) {
        String src = sourceId == null ? "" : sourceId;
        String actionName = action == null ? "" : action.name();
        String combined = src + '\u0000' + actionName;
        return Long.toHexString(fnv1a64(combined));
    }

    /**
     * FNV-1a 64-bit hash - deterministic and stable across JVM runs, used to keep the
     * persisted tracker keys short.
     */
    private static long fnv1a64(String input) {
        final long fnvOffsetBasis = 0xCBF29CE484222325L;
        final long fnvPrime = 0x100000001B3L;
        long hash = fnvOffsetBasis;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            hash ^= (c & 0xFF);
            hash *= fnvPrime;
            hash ^= ((c >> 8) & 0xFF);
            hash *= fnvPrime;
        }
        return hash;
    }
}
