package net.mcreator.jujutsucraft.addon.piercingblood;

import java.util.List;

import net.mcreator.jujutsucraft.addon.combat.ComboConstants;
import net.mcreator.jujutsucraft.addon.combat.NpcMartialProfile;
import net.mcreator.jujutsucraft.procedures.BlockDestroyAllDirectionProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.LogicBetrayalProcedure;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Normal-variant beam sweep: walks the sampled Catmull-Rom beam path and, at every sample, both
 * pierces living entities and carves terrain, reusing the base skill's persistent-data damage
 * contract.
 *
 * <p>For each sample the sweep:</p>
 * <ul>
 *   <li>Runs a <em>bounded</em> {@link AABB#ofSize} query for {@link LivingEntity} (excluding the
 *       caster). If any living target is present it writes the JJC
 *       {@code Damage}/{@code Range}/{@code knockback}/{@code projectile_type}/{@code effect}
 *       persistent-data contract onto the caster with the passed-in {@code damage} value and calls
 *       {@link RangeAttackProcedure#execute}, then plays the entity-cut sound at the struck
 *       position and emits a hit VFX (Requirements 6.2, 6.5, 19, 20.3).</li>
 *   <li>If the sample sits inside a non-air/solid block it writes the
 *       {@code BlockRange}/{@code BlockDamage} contract and calls
 *       {@link BlockDestroyAllDirectionProcedure#execute}, then plays the block-cut sound and emits
 *       a hit VFX (Requirements 6.4, 6.6, 19).</li>
 * </ul>
 *
 * <p>Critically, the sweep <strong>always advances to the next sample</strong> — a connect on any
 * one sample never terminates the walk, so the beam pierces through blocks and entities alike and
 * strikes every intersecting target along its whole length (Requirements 6.3, 6.4, Property 8).</p>
 *
 * <p>All world mutation runs server-side; the NBT contract mirrors the base
 * {@code PiercingBloodProcedure} exactly ({@link CompoundTag#putDouble} keys / value types) so the
 * shared {@link RangeAttackProcedure}/{@link BlockDestroyAllDirectionProcedure} resolvers behave
 * identically to the original skill.</p>
 */
public final class BeamSweep {

    /**
     * Full edge length (blocks) of the bounded per-sample entity query box. Matches the base
     * skill's {@code AABB.m_165882_(..., 0.5, 0.5, 0.5)} presence check (a small hit radius around
     * the sample point) so the sweep never performs an unbounded world query (Req 20.3).
     */
    private static final double HIT_QUERY_SIZE = 1.0;

    /** {@code Range} written to the damage contract, matching the base skill's beam range. */
    private static final double ATTACK_RANGE = 2.0;
    /** {@code knockback} written to the damage contract. */
    private static final double ATTACK_KNOCKBACK = 1.0;
    /** {@code projectile_type} written to the damage contract (1 = beam-style). */
    private static final double PROJECTILE_TYPE = 1.0;
    /** {@code effect} written to the damage contract (11 = blood flesh-hit effect id). */
    private static final double ATTACK_EFFECT = 11.0;

    /** {@code BlockRange} written before terrain destruction, matching the base skill. */
    private static final double BLOCK_RANGE = 2.0;
    private BeamSweep() {
    }

    /**
     * Sweeps the beam along {@code samples}, applying entity pierce + terrain carve at each sample
     * and continuing unconditionally to the next one.
     *
     * @param level   the server level to act in
     * @param caster  the casting entity that owns the persistent-data damage contract
     * @param samples the ordered beam path points (origin &rarr; head); {@code null}/empty is a no-op
     * @param damage  the (already decayed) damage magnitude to apply this tick
     * @param cfg     the active configuration snapshot
     */
    public static void apply(ServerLevel level, Entity caster, List<Vec3> samples, double damage,
                             PiercingBloodConfig cfg) {
        apply(level, caster, samples, damage, Math.max(0.0D, damage * 0.1D), cfg);
    }

    /**
     * Sweeps with an explicit block-damage magnitude. Base Piercing Blood uses a 10:1 entity:block
     * ratio ({@code 20 * CNT6} damage and {@code 2 * CNT6} block damage), so callers that already
     * know the charged power can pass the matching block value directly.
     */
    public static void apply(ServerLevel level, Entity caster, List<Vec3> samples, double damage,
                             double blockDamage, PiercingBloodConfig cfg) {
        if (level == null || caster == null || samples == null || samples.isEmpty()) {
            return;
        }
        VfxSystem effects = VfxSystem.get();

        int size = samples.size();
        boolean emittedEntityImpact = false;
        boolean emittedBlockImpact = false;
        for (int i = 0; i < size; i++) {
            Vec3 sample = samples.get(i);
            if (sample == null) {
                continue; // always continue to the next sample (Property 8)
            }

            Vec3 slashDir = slashDirection(samples, i);

            // --- Entity pierce (bounded query, Req 6.2, 20.3) ---
            if (sweepEntities(level, caster, sample, damage, slashDir, !emittedEntityImpact, effects)) {
                emittedEntityImpact = true;
            }

            // --- Terrain carve inside solid blocks (Req 6.4) ---
            if (sweepBlock(level, caster, sample, slashDir, !emittedBlockImpact, blockDamage, effects)) {
                emittedBlockImpact = true;
            }
        }
    }

    /**
     * Runs the bounded living-entity query at {@code sample} and, when any non-caster living target
     * is present, applies the JJC ranged-attack contract, plays the entity-cut sound, and emits a
     * hit VFX. Never terminates the sweep.
     */
    private static boolean sweepEntities(ServerLevel level, Entity caster, Vec3 sample, double damage,
                                         Vec3 slashDir, boolean emitImpact, VfxSystem vfx) {
        AABB box = AABB.ofSize(sample, HIT_QUERY_SIZE, HIT_QUERY_SIZE, HIT_QUERY_SIZE);
        List<LivingEntity> living = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != null && e != caster && e.isAlive() && !e.isSpectator()
                        && LogicAttackProcedure.execute(level, caster, e)
                        && !LogicBetrayalProcedure.execute(level, caster, e));
        if (living.isEmpty()) {
            return false;
        }

        writeDamageNbt(caster, damage);
        RangeAttackProcedure.execute(level, sample.x, sample.y, sample.z, caster);

        if (emitImpact) {
            // Cut sound at the nearest struck entity's position (Req 6.5).
            LivingEntity struck = living.get(0);
            SoundRouter.playEntityCut(level, struck);
            vfx.entityImpact(level, sample, slashDir); // Req 19
        }
        return true;
    }

    /**
     * Detects whether {@code sample} lies inside a non-air/solid block and, if so, applies the JJC
     * block-destruction contract, plays the block-cut sound, and emits a hit VFX. Never terminates
     * the sweep.
     */
    private static boolean sweepBlock(ServerLevel level, Entity caster, Vec3 sample, Vec3 slashDir,
                                      boolean emitImpact, double blockDamage, VfxSystem vfx) {
        BlockPos pos = BlockPos.containing(sample.x, sample.y, sample.z);
        // "non-air/solid block": mirror the base skill's obstruction test (isEmptyBlock == air-like).
        if (level.isEmptyBlock(pos)) {
            return false;
        }

        writeBlockNbt(caster, blockDamage);
        BlockDestroyAllDirectionProcedure.execute(level, sample.x, sample.y, sample.z, caster);

        if (emitImpact) {
            SoundRouter.playBlockCut(level, pos); // Req 6.6
            vfx.blockImpact(level, sample, slashDir); // Req 19
        }
        return true;
    }

    /**
     * Writes the JJC ranged-attack persistent-data contract onto the caster with the passed-in
     * {@code damage}, mirroring the base {@code PiercingBloodProcedure}
     * (Damage/Range/knockback/projectile_type/effect) exactly in key names and value types.
     */
    private static void writeDamageNbt(Entity caster, double damage) {
        CompoundTag data = caster.getPersistentData();
        NpcMartialProfile.markCommittedSkillHit(data,
                (int)Math.round(caster.getPersistentData().getDouble("skill")), caster.tickCount);
        data.putDouble("Damage", damage);
        data.putDouble("Range", ATTACK_RANGE);
        data.putDouble("knockback", ATTACK_KNOCKBACK);
        data.putDouble("projectile_type", PROJECTILE_TYPE);
        data.putDouble("effect", ATTACK_EFFECT);
    }

    /**
     * Writes the JJC block-destruction persistent-data contract onto the caster, mirroring the base
     * {@code PiercingBloodProcedure} (BlockRange/BlockDamage).
     */
    private static void writeBlockNbt(Entity caster, double blockDamage) {
        CompoundTag data = caster.getPersistentData();
        data.putDouble("BlockRange", BLOCK_RANGE);
        data.putDouble("BlockDamage", Math.max(0.0D, blockDamage));
    }

    /**
     * Derives the local slash direction at sample {@code i} from consecutive samples
     * ({@code samples[i+1] - samples[i]}), falling back to the previous segment for the final
     * sample and to "up" when no usable direction exists.
     */
    private static Vec3 slashDirection(List<Vec3> samples, int i) {
        int size = samples.size();
        if (i + 1 < size) {
            Vec3 next = samples.get(i + 1);
            Vec3 cur = samples.get(i);
            if (next != null && cur != null) {
                Vec3 dir = next.subtract(cur);
                if (dir.lengthSqr() > 1.0e-8) {
                    return dir;
                }
            }
        }
        if (i - 1 >= 0) {
            Vec3 cur = samples.get(i);
            Vec3 prev = samples.get(i - 1);
            if (cur != null && prev != null) {
                Vec3 dir = cur.subtract(prev);
                if (dir.lengthSqr() > 1.0e-8) {
                    return dir;
                }
            }
        }
        return new Vec3(0.0, 1.0, 0.0);
    }
}
