package net.mcreator.jujutsucraft.addon.limb;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.client.Minecraft;

/**
 * Client-side tracker for the short "bare skin" window after a limb finishes reversing.
 *
 * <p>When a limb completes its reverse cursed technique regrowth it briefly stays as fresh, bare
 * skin before the player's clothing/overlay is restored. This avoids the jarring effect of fully
 * clothed limbs popping in the instant a limb finishes regenerating.</p>
 */
public final class LimbRegrowthClientState {
    /** Default seconds the limb stays bare before clothing/armor returns (overridden by gamerule). */
    private static final long DEFAULT_CLOTHING_DELAY_SECONDS = 15L;
    /** Per-entity map of the moment each limb finished regrowing. */
    private static final Map<Integer, EnumMap<LimbType, Long>> COMPLETION = new ConcurrentHashMap<Integer, EnumMap<LimbType, Long>>();

    private LimbRegrowthClientState() {
    }

    /**
     * Records that a limb has just finished regrowing, starting its bare-skin delay window.
     *
     * @param entityId runtime entity id
     * @param type limb that completed regrowth
     */
    public static void markCompleted(int entityId, LimbType type) {
        COMPLETION.computeIfAbsent(Integer.valueOf(entityId), k -> new EnumMap<LimbType, Long>(LimbType.class)).put(type, Long.valueOf(System.currentTimeMillis()));
    }

    /**
     * Clears any pending bare-skin delay for a limb (e.g. when it is severed again).
     *
     * @param entityId runtime entity id
     * @param type limb to clear
     */
    public static void clearCompleted(int entityId, LimbType type) {
        EnumMap<LimbType, Long> map = COMPLETION.get(Integer.valueOf(entityId));
        if (map == null) {
            return;
        }
        map.remove(type);
        if (map.isEmpty()) {
            COMPLETION.remove(Integer.valueOf(entityId));
        }
    }

    /**
     * Checks whether a limb is currently in its post-regrowth bare-skin window.
     *
     * @param entityId runtime entity id
     * @param type limb being queried
     * @return {@code true} while clothing should remain hidden after a fresh regrowth
     */
    public static boolean isInClothingDelay(int entityId, LimbType type) {
        EnumMap<LimbType, Long> map = COMPLETION.get(Integer.valueOf(entityId));
        if (map == null) {
            return false;
        }
        Long completed = map.get(type);
        if (completed == null) {
            return false;
        }
        long delayMs = LimbRegrowthClientState.clothingDelayMs();
        if (delayMs <= 0L) {
            // 0 seconds means the limb stays bare until the player respawns (which clears this state).
            return true;
        }
        if (System.currentTimeMillis() - completed.longValue() >= delayMs) {
            // The window has elapsed; clean up so normal clothed rendering resumes.
            LimbRegrowthClientState.clearCompleted(entityId, type);
            return false;
        }
        return true;
    }

    /**
     * Resolves the configured bare-skin window in milliseconds from the synced gamerule.
     *
     * @return delay in milliseconds; {@code 0} when clothing should only return on respawn
     */
    private static long clothingDelayMs() {
        Minecraft mc = Minecraft.getInstance();
        int seconds = AddonGameRules.clientIntValue(mc != null ? mc.level : null, AddonGameRules.LIMB_CLOTHES_RECOVERY_SECONDS, (int)DEFAULT_CLOTHING_DELAY_SECONDS);
        return (long)Math.max(0, seconds) * 1000L;
    }

    /**
     * Checks whether any limb on an entity is still in its bare-skin window.
     *
     * @param entityId runtime entity id
     * @return {@code true} when at least one limb should keep clothing hidden
     */
    public static boolean hasAnyDelay(int entityId) {
        EnumMap<LimbType, Long> map = COMPLETION.get(Integer.valueOf(entityId));
        if (map == null) {
            return false;
        }
        for (LimbType type : LimbType.values()) {
            if (LimbRegrowthClientState.isInClothingDelay(entityId, type)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Removes all tracked delay state for one entity.
     *
     * @param entityId runtime entity id
     */
    public static void remove(int entityId) {
        COMPLETION.remove(Integer.valueOf(entityId));
    }

    /**
     * Clears all tracked delay state.
     */
    public static void clear() {
        COMPLETION.clear();
    }
}
