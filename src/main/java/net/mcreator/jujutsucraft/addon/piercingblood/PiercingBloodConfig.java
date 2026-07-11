package net.mcreator.jujutsucraft.addon.piercingblood;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.minecraft.world.entity.Entity;

/**
 * Immutable, per-tick snapshot of every Piercing Blood rework tunable, with range clamping applied
 * at read time.
 *
 * <p>{@link #read(Entity)} reads each configured {@link AddonGameRules} value exactly once and
 * clamps it to the documented range from the design's configuration table, since the game-rule
 * registry performs no min/max clamping itself. Percent rules are read through
 * {@link AddonGameRules#percent(Entity, net.minecraft.world.level.GameRules.Key, int)} (which
 * returns {@code value / 100}); tick and block counts are read through
 * {@link AddonGameRules#nonNegativeInt(Entity, net.minecraft.world.level.GameRules.Key, int)}. When
 * no world/level context is available (e.g. {@code caster == null} or a level without game rules),
 * the accessors return the documented defaults, so the snapshot is always well-defined and the
 * skill works unconfigured (Requirements 21.2, 21.3, 21.4).</p>
 *
 * <p>The operating-radius bounds are additionally cross-clamped so {@code radiusMin <= radiusMax}
 * always holds, regardless of how the two independent rules are configured.</p>
 *
 * <p>A handful of values used by the handlers and the shard entity are not part of Requirement 21's
 * mandated rule list (initial damage magnitude, FOV zoom, shard speed / turn rate / hit inflation).
 * They are exposed here as constant-backed accessors so callers have a single, consistent config
 * surface; they may be promoted to game rules later without changing the call sites.</p>
 */
public final class PiercingBloodConfig {

    // ===== Documented defaults (mirror the AddonGameRules registration) =====
    private static final int DEFAULT_BEAM_LENGTH_BLOCKS = 60;
    private static final int DEFAULT_MAX_DURATION_TICKS = 100;
    private static final int DEFAULT_DAMAGE_FLOOR_PERCENT = 25;
    private static final int DEFAULT_CATCH_UP_PERCENT = 40;
    private static final int DEFAULT_MAX_CHARGE_TICKS = 80;
    private static final int DEFAULT_MAX_SHARD_COUNT = 10;
    private static final int DEFAULT_SHARDS_PER_TARGET_CAP = 2;
    private static final int DEFAULT_RADIUS_MIN_BLOCKS = 5;
    private static final int DEFAULT_RADIUS_MAX_BLOCKS = 20;
    private static final int DEFAULT_SHARD_LIFETIME_TICKS = 210;
    private static final int DEFAULT_PARTICLE_BUDGET = 64;
    private static final int DEFAULT_NORMAL_HOLD_MAX_CE_PER_SECOND = 40;
    private static final int DEFAULT_CROUCH_CHARGE_MAX_CE_PER_SECOND = 50;
    private static final int DEFAULT_CONVERGENCE_COST_REDUCTION_PERCENT = 50;
    private static final int DEFAULT_SHARD_NPC_COUNTER_CHANCE_PERCENT = 12;

    // ===== Documented clamp ranges (design configuration table) =====
    private static final int BEAM_LENGTH_MIN = 8;
    private static final int BEAM_LENGTH_MAX = 128;
    private static final int MAX_DURATION_MIN = 20;
    private static final int MAX_DURATION_MAX = 1200;
    private static final int CATCH_UP_PERCENT_MIN = 1;
    private static final int CATCH_UP_PERCENT_MAX = 100;
    private static final int DAMAGE_FLOOR_PERCENT_MIN = 0;
    private static final int DAMAGE_FLOOR_PERCENT_MAX = 100;
    private static final int MAX_CHARGE_MIN = 1;
    private static final int MAX_CHARGE_MAX = 600;
    private static final int MAX_SHARD_MIN = 5;
    private static final int MAX_SHARD_MAX = 32;
    private static final int SHARDS_PER_TARGET_MIN = 1;
    private static final int SHARDS_PER_TARGET_MAX = 32;
    private static final int RADIUS_MIN_FLOOR = 1;
    private static final int RADIUS_MAX_CEIL = 64;
    private static final int SHARD_LIFETIME_MIN = 20;
    private static final int SHARD_LIFETIME_MAX = 1200;
    private static final int PARTICLE_BUDGET_MIN = 0;
    private static final int PARTICLE_BUDGET_MAX = 512;
    private static final int CE_PER_SECOND_MIN = 0;
    private static final int CE_PER_SECOND_MAX = 10000;
    private static final int COST_REDUCTION_PERCENT_MIN = 0;
    private static final int COST_REDUCTION_PERCENT_MAX = 100;
    private static final int NPC_COUNTER_CHANCE_MIN = 0;
    private static final int NPC_COUNTER_CHANCE_MAX = 100;

    // ===== Derived / internal constants (not part of Requirement 21's mandated rule list) =====
    /** Base beam magnitude, matching the base skill's {@code Damage} magnitude for parity. */
    private static final double INITIAL_DAMAGE = 20.0;
    /** FOV modifier applied while the Normal variant is active (&lt; 1 zooms in). */
    private static final float FOV_ZOOM = 0.6f;

    private final boolean reworkEnabled;
    private final int beamLengthBlocks;
    private final int normalMaxDurationTicks;
    private final double damageFloorFraction;
    private final double catchUpFactor;
    private final int maxChargeTicks;
    private final int maxShardCount;
    private final int shardsPerTargetCap;
    private final int radiusMin;
    private final int radiusMax;
    private final int shardLifetimeTicks;
    private final int particleBudget;
    private final int normalHoldMaxCePerSecond;
    private final int crouchChargeMaxCePerSecond;
    private final double convergenceCostMultiplier;
    private final boolean shardNpcCounterEnabled;
    private final int shardNpcCounterChancePercent;

    private PiercingBloodConfig(boolean reworkEnabled, int beamLengthBlocks, int normalMaxDurationTicks,
                                double damageFloorFraction, double catchUpFactor, int maxChargeTicks,
                                int maxShardCount, int shardsPerTargetCap, int radiusMin, int radiusMax,
                                int shardLifetimeTicks, int particleBudget, int normalHoldMaxCePerSecond,
                                int crouchChargeMaxCePerSecond, double convergenceCostMultiplier,
                                boolean shardNpcCounterEnabled, int shardNpcCounterChancePercent) {
        this.reworkEnabled = reworkEnabled;
        this.beamLengthBlocks = beamLengthBlocks;
        this.normalMaxDurationTicks = normalMaxDurationTicks;
        this.damageFloorFraction = damageFloorFraction;
        this.catchUpFactor = catchUpFactor;
        this.maxChargeTicks = maxChargeTicks;
        this.maxShardCount = maxShardCount;
        this.shardsPerTargetCap = shardsPerTargetCap;
        this.radiusMin = radiusMin;
        this.radiusMax = radiusMax;
        this.shardLifetimeTicks = shardLifetimeTicks;
        this.particleBudget = particleBudget;
        this.normalHoldMaxCePerSecond = normalHoldMaxCePerSecond;
        this.crouchChargeMaxCePerSecond = crouchChargeMaxCePerSecond;
        this.convergenceCostMultiplier = convergenceCostMultiplier;
        this.shardNpcCounterEnabled = shardNpcCounterEnabled;
        this.shardNpcCounterChancePercent = shardNpcCounterChancePercent;
    }

    /**
     * Snapshots every tunable once, reading through the {@link AddonGameRules} accessors and
     * clamping each field to its documented range. Falls back to the documented defaults when
     * {@code caster} (and therefore its level/game-rule context) is unavailable.
     *
     * @param caster the casting entity, or {@code null} when no world context is available
     * @return an immutable, fully-clamped configuration snapshot
     */
    public static PiercingBloodConfig read(Entity caster) {
        boolean reworkEnabled = AddonGameRules.enabled(caster, AddonGameRules.PIERCING_BLOOD_REWORK_ENABLED);

        int beamLength = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_BEAM_LENGTH_BLOCKS, DEFAULT_BEAM_LENGTH_BLOCKS),
                BEAM_LENGTH_MIN, BEAM_LENGTH_MAX);

        int maxDuration = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_MAX_DURATION_TICKS, DEFAULT_MAX_DURATION_TICKS),
                MAX_DURATION_MIN, MAX_DURATION_MAX);

        double damageFloorFraction = clampDouble(
                AddonGameRules.percent(caster, AddonGameRules.PIERCING_BLOOD_DAMAGE_FLOOR_PERCENT, DEFAULT_DAMAGE_FLOOR_PERCENT),
                DAMAGE_FLOOR_PERCENT_MIN / 100.0D, DAMAGE_FLOOR_PERCENT_MAX / 100.0D);

        double catchUpFactor = clampDouble(
                AddonGameRules.percent(caster, AddonGameRules.PIERCING_BLOOD_CATCH_UP_PERCENT, DEFAULT_CATCH_UP_PERCENT),
                CATCH_UP_PERCENT_MIN / 100.0D, CATCH_UP_PERCENT_MAX / 100.0D);

        int maxChargeTicks = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_MAX_CHARGE_TICKS, DEFAULT_MAX_CHARGE_TICKS),
                MAX_CHARGE_MIN, MAX_CHARGE_MAX);
        int maxShardCount = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_MAX_SHARD_COUNT, DEFAULT_MAX_SHARD_COUNT),
                MAX_SHARD_MIN, MAX_SHARD_MAX);

        int shardsPerTargetCap = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_SHARDS_PER_TARGET_CAP, DEFAULT_SHARDS_PER_TARGET_CAP),
                SHARDS_PER_TARGET_MIN, SHARDS_PER_TARGET_MAX);

        // Read both radius bounds independently, then cross-clamp so radiusMin <= radiusMax.
        int rawRadiusMin = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_RADIUS_MIN_BLOCKS, DEFAULT_RADIUS_MIN_BLOCKS),
                RADIUS_MIN_FLOOR, RADIUS_MAX_CEIL);
        int rawRadiusMax = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_RADIUS_MAX_BLOCKS, DEFAULT_RADIUS_MAX_BLOCKS),
                RADIUS_MIN_FLOOR, RADIUS_MAX_CEIL);
        int radiusMin = Math.min(rawRadiusMin, rawRadiusMax);
        int radiusMax = Math.max(rawRadiusMin, rawRadiusMax);

        int shardLifetimeTicks = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_SHARD_LIFETIME_TICKS, DEFAULT_SHARD_LIFETIME_TICKS),
                SHARD_LIFETIME_MIN, SHARD_LIFETIME_MAX);

        int particleBudget = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_PARTICLE_BUDGET, DEFAULT_PARTICLE_BUDGET),
                PARTICLE_BUDGET_MIN, PARTICLE_BUDGET_MAX);

        int normalHoldMaxCePerSecond = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_NORMAL_HOLD_MAX_CE_PER_SECOND,
                        DEFAULT_NORMAL_HOLD_MAX_CE_PER_SECOND),
                CE_PER_SECOND_MIN, CE_PER_SECOND_MAX);

        int crouchChargeMaxCePerSecond = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_CROUCH_CHARGE_MAX_CE_PER_SECOND,
                        DEFAULT_CROUCH_CHARGE_MAX_CE_PER_SECOND),
                CE_PER_SECOND_MIN, CE_PER_SECOND_MAX);

        int costReductionPercent = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_CONVERGENCE_COST_REDUCTION_PERCENT,
                        DEFAULT_CONVERGENCE_COST_REDUCTION_PERCENT),
                COST_REDUCTION_PERCENT_MIN, COST_REDUCTION_PERCENT_MAX);
        double convergenceCostMultiplier = 1.0D - costReductionPercent / 100.0D;

        boolean shardNpcCounterEnabled = AddonGameRules.enabled(caster,
                AddonGameRules.PIERCING_BLOOD_REWORK_ENABLED,
                AddonGameRules.PIERCING_BLOOD_SHARD_NPC_COUNTER_ENABLED);
        int shardNpcCounterChancePercent = clamp(
                AddonGameRules.nonNegativeInt(caster, AddonGameRules.PIERCING_BLOOD_SHARD_NPC_COUNTER_CHANCE_PERCENT,
                        DEFAULT_SHARD_NPC_COUNTER_CHANCE_PERCENT),
                NPC_COUNTER_CHANCE_MIN, NPC_COUNTER_CHANCE_MAX);

        return new PiercingBloodConfig(reworkEnabled, beamLength, maxDuration, damageFloorFraction,
                catchUpFactor, maxChargeTicks, maxShardCount, shardsPerTargetCap, radiusMin, radiusMax,
                shardLifetimeTicks, particleBudget, normalHoldMaxCePerSecond, crouchChargeMaxCePerSecond,
                convergenceCostMultiplier, shardNpcCounterEnabled, shardNpcCounterChancePercent);
    }

    // ===== Accessors =====

    /** @return whether the rework routing is enabled (mirrors the toggle game rule). */
    public boolean reworkEnabled() {
        return reworkEnabled;
    }

    /** @return the beam length in blocks, clamped to {@code [8, 128]}. */
    public int beamLengthBlocks() {
        return beamLengthBlocks;
    }

    /** @return the Normal variant maximum cast duration in ticks, clamped to {@code [20, 1200]}. */
    public int normalMaxDurationTicks() {
        return normalMaxDurationTicks;
    }

    /** @return the damage floor as a fraction of initial damage, in {@code [0.0, 1.0]}. */
    public double damageFloorFraction() {
        return damageFloorFraction;
    }

    /** @return the per-tick view-steering catch-up factor, in {@code [0.01, 1.0]}. */
    public double catchUpFactor() {
        return catchUpFactor;
    }

    /** @return the Crouch variant maximum charge time in ticks, clamped to {@code [1, 600]}. */
    public int maxChargeTicks() {
        return maxChargeTicks;
    }

    /** @return the legacy configured shard cap; crouch gameplay is fixed to ten charged entities. */
    public int maxShardCount() {
        return maxShardCount;
    }

    /** @return the maximum number of shards allowed to track a single target, clamped to {@code [1, 32]}. */
    public int shardsPerTargetCap() {
        return shardsPerTargetCap;
    }

    /** @return the minimum operating radius in blocks; always {@code <= radiusMax()}. */
    public int radiusMin() {
        return radiusMin;
    }

    /** @return the maximum operating radius in blocks; always {@code >= radiusMin()}. */
    public int radiusMax() {
        return radiusMax;
    }

    /** @return the shard lifetime in ticks, clamped to {@code [20, 1200]}. */
    public int shardLifetimeTicks() {
        return shardLifetimeTicks;
    }

    /** @return the per-effect particle budget, clamped to {@code [0, 512]}. */
    public int particleBudget() {
        return particleBudget;
    }

    /** @return the full-ramp extra normal-hold CE drain per second. */
    public int normalHoldMaxCePerSecond() {
        return normalHoldMaxCePerSecond;
    }

    /** @return the full-ramp extra crouch-charge CE drain per second. */
    public int crouchChargeMaxCePerSecond() {
        return crouchChargeMaxCePerSecond;
    }

    /** @return multiplier applied to extra CE drain after Convergence focus is consumed. */
    public double convergenceCostMultiplier() {
        return convergenceCostMultiplier;
    }

    /** @return whether targeted non-player mobs can counterattack crouch blood shards. */
    public boolean shardNpcCounterEnabled() {
        return shardNpcCounterEnabled;
    }

    /** @return per-check chance percent for targeted non-player mob shard counterattacks. */
    public int shardNpcCounterChancePercent() {
        return shardNpcCounterChancePercent;
    }

    /** @return the initial (undecayed) beam damage magnitude (constant, parity with base skill). */
    public double initialDamage() {
        return INITIAL_DAMAGE;
    }

    /** @return the FOV modifier applied while the Normal variant is active (constant). */
    public float fovZoom() {
        return FOV_ZOOM;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampDouble(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
