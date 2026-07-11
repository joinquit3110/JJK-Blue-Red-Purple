package net.mcreator.jujutsucraft.addon.piercingblood;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/**
 * Bridges the base skill's sustain semantics to the reworked controller.
 *
 * <p>The base {@code PiercingBloodProcedure.execute} is invoked once per tick for
 * as long as the caster holds the skill key. There is no explicit "released"
 * event: the sustain simply stops producing invocations. This class turns that
 * implicit signal into an explicit hold/release query.
 *
 * <p>The bridge records the game-time tick of the most recent invocation under
 * the persistent-data key {@value #LAST_SEEN_KEY} (using the {@code jjkbrp_}
 * namespace so it never collides with the base skill's {@code cnt*}/{@code PRESS_Z}
 * counters). "Held this tick" is defined as "the procedure was invoked this tick",
 * and release is detected as the absence of an invocation for at least one tick
 * (the stamp falls behind the current game time).
 *
 * <p>This class intentionally uses {@code caster.getPersistentData()} directly so
 * it compiles and functions standalone, ahead of {@code PiercingBloodState}.
 */
public final class SkillInput {

    /** Persistent-data key holding the game-time tick of the last invocation. */
    public static final String LAST_SEEN_KEY = "jjkbrp_pb_last_seen";

    /**
     * The base skill's hold flag. {@code KeyStartTechniqueOnKeyPressedProcedure} sets it
     * {@code true} on key press and {@code KeyStartTechniqueOnKeyReleasedProcedure} sets it
     * {@code false} on release; NPC AI procedures drive it the same way. This is the authoritative
     * "is the skill key held this tick" signal for both players and mobs.
     */
    public static final String PRESS_Z_KEY = "PRESS_Z";

    /**
     * Sentinel returned by {@link #lastSeen(Entity)} when no stamp has ever been
     * recorded for the caster.
     */
    public static final long NEVER_SEEN = Long.MIN_VALUE;

    private SkillInput() {
    }

    /**
     * Returns whether the skill key is held this tick and refreshes the last-seen
     * stamp to the current game time.
     *
     * <p>The hold state is read from the base skill's {@link #PRESS_Z_KEY} persistent-data flag,
     * which the base input procedures set {@code true} on key press and {@code false} on release
     * (and which NPC AI procedures drive equivalently). Reading this flag — rather than assuming
     * "invoked this tick == held" — is what lets the Normal variant actually end on release and lets
     * the Crouch variant reach its release/fire branch.</p>
     *
     * <p>The side effect of stamping the current game time additionally allows
     * {@link #isReleased(Entity)} to recognise a release via a stale stamp when the technique
     * dispatcher stops invoking the skill entirely (e.g. the master {@code skill} flag was cleared).</p>
     *
     * @param caster the entity executing the skill; {@code null} is treated as not held
     * @return {@code true} while the skill key is held, {@code false} once released
     */
    public static boolean isHeld(Entity caster) {
        if (caster == null) {
            return false;
        }
        markSeen(caster);
        return caster.getPersistentData().getBoolean(PRESS_Z_KEY);
    }

    /**
     * Stamps the current game time as the last tick the skill was seen (invoked).
     *
     * @param caster the entity executing the skill; {@code null} is ignored
     */
    public static void markSeen(Entity caster) {
        if (caster == null) {
            return;
        }
        caster.getPersistentData().putLong(LAST_SEEN_KEY, caster.level().getGameTime());
    }

    /**
     * Returns the game-time tick at which the skill was most recently seen, or
     * {@link #NEVER_SEEN} if no invocation has ever been recorded.
     *
     * @param caster the entity executing the skill; {@code null} yields {@link #NEVER_SEEN}
     * @return the last-seen game-time stamp, or {@link #NEVER_SEEN}
     */
    public static long lastSeen(Entity caster) {
        if (caster == null) {
            return NEVER_SEEN;
        }
        CompoundTag data = caster.getPersistentData();
        return data.contains(LAST_SEEN_KEY) ? data.getLong(LAST_SEEN_KEY) : NEVER_SEEN;
    }

    /**
     * Returns whether the skill has been released, i.e. the procedure has not been
     * invoked for at least one full tick. This is used by the deferred-cleanup
     * sweep and by the next invocation of a fresh activation to finalise the
     * previous cast; it complements {@link #isHeld(Entity)}, which reflects the
     * in-invocation hold state.
     *
     * @param caster the entity executing the skill; {@code null} counts as released
     * @return {@code true} if no invocation has occurred within the last tick
     */
    public static boolean isReleased(Entity caster) {
        if (caster == null) {
            return true;
        }
        long last = lastSeen(caster);
        if (last == NEVER_SEEN) {
            return true;
        }
        return caster.level().getGameTime() - last > 1L;
    }

    /**
     * Clears the last-seen stamp so a subsequent activation starts fresh. Invoked
     * as part of state teardown when a cast ends.
     *
     * @param caster the entity executing the skill; {@code null} is ignored
     */
    public static void clear(Entity caster) {
        if (caster == null) {
            return;
        }
        caster.getPersistentData().remove(LAST_SEEN_KEY);
    }
}
