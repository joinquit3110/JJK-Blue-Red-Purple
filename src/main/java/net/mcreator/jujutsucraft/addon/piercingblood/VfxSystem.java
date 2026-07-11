package net.mcreator.jujutsucraft.addon.piercingblood;

import java.util.List;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Backend-swappable visual-effects abstraction for the Piercing Blood rework.
 *
 * <p>The interface deliberately exposes only <em>semantic</em> effect requests — "draw the beam",
 * "converge the charge", "play a hit" — and never the concrete particle types or counts. Because
 * gameplay code talks to this seam instead of {@link ServerLevel#sendParticles} directly, the
 * default {@link ParticleVfxBackend} can be replaced wholesale (e.g. by a mod-particle or
 * no-op backend) without touching any gameplay logic (Requirement 17.6).</p>
 *
 * <p>All calls are expected to run server-side; {@link ServerLevel#sendParticles} broadcasts the
 * emitted particles to nearby clients. Each call honours the per-effect particle budget
 * (Requirement 20.1, Property 17): the backend never emits more particles for a single semantic
 * request than the configured {@code Particle_Budget}.</p>
 */
public interface VfxSystem {

    /**
     * Renders the Normal-variant blood beam: a base-mod red particle body between consecutive path
     * samples, a soft glow layer, and a small arrow accent at the leading head.
     *
     * @param level   the server level to emit into
     * @param samples the sampled beam path points, in order from origin to head (may be empty)
     * @param head    the leading beam head position (may be {@code null} when there is no head yet)
     */
    void beam(ServerLevel level, List<Vec3> samples, Vec3 head);

    /**
     * Renders the Crouch-variant charge convergence: glow particles curving inward toward the
     * caster's hand anchors while the attack is being charged (Requirements 10.1, 10.2).
     *
     * @param level       the server level to emit into
     * @param handAnchors the caster's hand anchor positions the glow converges toward
     */
    void chargeConverge(ServerLevel level, Vec3[] handAnchors);

    /**
     * Renders normal Piercing Blood charge: two symmetric compressed blood clumps behind the caster
     * feeding a continuous stream into the two hands.
     */
    default void normalCharge(ServerLevel level, Entity caster, Vec3[] hands, int charge, int maxCharge) {
        chargeConverge(level, hands);
    }

    /** Renders the one-shot full-charge burst cue around the caster. */
    default void fullChargeBurst(ServerLevel level, Entity caster) {
    }

    /**
     * Renders an impact burst at a hit location: a short impact flash and pulled-in glow oriented
     * along the slash direction.
     *
     * @param level    the server level to emit into
     * @param pos      the world position of the hit
     * @param slashDir the slash direction (need not be normalised; {@code null}/zero falls back to up)
     */
    void hit(ServerLevel level, Vec3 pos, Vec3 slashDir);

    /** Renders an impact burst for a blood hit on a living target. */
    default void entityImpact(ServerLevel level, Vec3 pos, Vec3 slashDir) {
        hit(level, pos, slashDir);
    }

    /** Renders an impact burst for a blood hit against terrain. */
    default void blockImpact(ServerLevel level, Vec3 pos, Vec3 slashDir) {
        hit(level, pos, slashDir);
    }

    /**
     * Renders the trailing "tail" of a moving blood shard as a short base-mod red particle line
     * behind the shard's position along its travel direction.
     *
     * @param level    the server level to emit into
     * @param pos      the shard's current position (leading edge)
     * @param velocity the shard's current velocity (defines the tail direction/length)
     */
    void shardTrail(ServerLevel level, Vec3 pos, Vec3 velocity);

    /**
     * Renders a moving shard trail over the full segment travelled this tick. Backends that do not
     * need segment-aware emission may fall back to the legacy single-position trail.
     *
     * @param level    the server level to emit into
     * @param from     the shard position before movement
     * @param to       the shard position after movement
     * @param velocity the shard velocity for the current tick
     */
    default void shardTrailSegment(ServerLevel level, Vec3 from, Vec3 to, Vec3 velocity) {
        shardTrail(level, to, velocity);
    }

    /**
     * Renders the Crouch-variant charge: {@code orbCount} blood orbs hang still on a ring around the
     * caster. Each newly consumed orb sweeps once along its own curved path into the space before the
     * caster's hands, then disappears.
     *
     * @param level    the server level to emit into
     * @param center   the caster's chest/centre the orb ring is arranged around
     * @param hands    the caster's two hand anchors the consumed orbs fly into
     * @param handMid  the midpoint of the hands (arc destination reference)
     * @param orbCount the total number of suspended orbs
     * @param consumed how many orbs have peeled off and are arcing into the hands
     * @param distance how far the suspended orbs hang from the caster (blocks)
     * @param charge   the current charge tick (drives arc animation phase)
     * @param maxCharge the charge tick at which every orb is consumed
     */
    void chargeOrbs(ServerLevel level, Vec3 center, Vec3[] hands, Vec3 handMid,
                    int orbCount, int consumed, double distance, int charge, int maxCharge);

    /**
     * @return the active, swappable VFX backend. The default is {@link ParticleVfxBackend#INSTANCE}
     *         (Requirement 17.6).
     */
    static VfxSystem get() {
        return ParticleVfxBackend.INSTANCE;
    }
}
