package net.mcreator.jujutsucraft.addon.piercingblood;

import java.util.List;

import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.LogicBetrayalProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Crouch variant: charge, fire an impact beam, then emit auto-homing blood from the explosion
 * center.
 */
final class CrouchVariantHandler {

    /** Blocks the fire beam head advances per tick, so release is visible rather than hitscan. */
    private static final double FIRE_BEAM_SPEED = 2.85D;
    /** Full edge length of the moving fire-beam entity collision probe. */
    private static final double FIRE_PROBE_SIZE = 0.8D;
    /** Step size used to catch entity collision along a fast fire-beam segment. */
    private static final double FIRE_ENTITY_STEP = 0.25D;
    /** Visual ticks a newly consumed charge orb spends flying into the hands before disappearing. */
    private static final int ORB_CONSUME_TRAVEL_TICKS = 16;
    /** Distance in blocks the suspended charge orbs hang out from the caster. */
    private static final double ORB_DISTANCE = 6.5D;
    /** Fallback target search radius used when no config is available. */
    private static final double HOMING_SEARCH_RADIUS_BASE = 28.0D;
    /** Crouch burst has no free baseline; each consumed charge orb adds one shard. */
    private static final int HOMING_MIN_SHARDS = 0;
    /** User-facing maximum crouch blood shard/entity count. */
    private static final int CROUCH_MAX_SHARDS = 10;
    /** Charged power cap for the homing burst. */
    private static final double HOMING_MAX_CNT6 = 5.0D;
    private static final int CONVERGENCE_CHARGE_ORBS = 2;

    private CrouchVariantHandler() {
    }

    static void tick(ServerLevel level, Entity caster, PiercingBloodState s,
                     PiercingBloodConfig cfg, boolean holding) {
        if (level == null || caster == null || s == null || cfg == null) {
            return;
        }

        if (s.isBursting()) {
            tickBurst(level, caster, s, cfg);
            return;
        }

        if (s.isFiring()) {
            tickFireBeam(level, caster, s, cfg);
            return;
        }

        if (holding) {
            int charge = Math.min(s.charge() + 1, cfg.maxChargeTicks() + ORB_CONSUME_TRAVEL_TICKS);
            s.setCharge(charge);
            int focusBefore = s.convergenceFocus();
            int focus = ensureConvergenceFocus(level, caster, s);
            if (focusBefore == 0 && focus > 0) {
                charge = chargeAfterConvergenceBonus(charge, focus, cfg);
                s.setCharge(charge);
            }
            double ceProgress = cfg.maxChargeTicks() <= 0
                    ? 1.0D
                    : (double) Math.min(charge, cfg.maxChargeTicks()) / (double) cfg.maxChargeTicks();
            double ceCost = PiercingBloodCe.rampedCostPerTick(cfg.crouchChargeMaxCePerSecond(),
                    ceProgress, focus, cfg);
            if (!PiercingBloodCe.spend(caster, ceCost)) {
                s.markEnd();
                return;
            }
            if (charge >= cfg.maxChargeTicks()) {
                playFullChargeCue(level, caster, s);
            }
            chargeOrbs(level, caster, cfg, charge);
            return;
        }

        int charge = s.charge();
        double cnt6 = cnt6FromCharge(charge, cfg);
        double searchRadius = searchRadiusFromCharge(charge, cfg);

        Vec3 start = NormalVariantHandler.handMidpoint(caster);
        Vec3 direction = safeLook(caster);
        Vec3 maxImpact = start.add(direction.scale(cfg.beamLengthBlocks()));
        SegmentImpact releaseImpact = firstSegmentImpact(level, caster, start, maxImpact);
        Vec3 impact = releaseImpact != null ? releaseImpact.pos : maxImpact;
        int shardCount = homingShardCount(charge, cfg);
        if (shardCount <= 0) {
            s.markEnd();
            return;
        }

        s.beginFiring(
                start,
                impact,
                shardCount,
                searchRadius,
                cnt6,
                direction);
        SoundRouter.playStartClap(level, caster);
    }

    private static int ensureConvergenceFocus(ServerLevel level, Entity caster, PiercingBloodState s) {
        int focus = s.convergenceFocus();
        if (focus > 0) {
            return focus;
        }
        Vec3 origin = NormalVariantHandler.handMidpoint(caster);
        focus = ConvergenceFocus.consume(level, caster, origin, 1);
        if (focus > 0) {
            s.setConvergenceFocus(focus);
        }
        return focus;
    }

    private static void tickFireBeam(ServerLevel level, Entity caster, PiercingBloodState s,
                                     PiercingBloodConfig cfg) {
        Vec3 impact = s.fireImpact();
        Vec3 head = s.fireHead();
        if (impact == null || head == null) {
            detonate(level, caster, s, cfg, impact != null ? impact : head);
            return;
        }

        Vec3 direction = s.fireDirection();
        if (direction == null || direction.lengthSqr() <= 1.0E-8D) {
            direction = impact.subtract(head);
        }
        direction = direction.lengthSqr() > 1.0E-8D ? direction.normalize() : safeLook(caster);

        Vec3 toImpact = impact.subtract(head);
        double remaining = toImpact.length();
        boolean arrived = remaining <= FIRE_BEAM_SPEED;
        Vec3 nextHead = arrived ? impact : head.add(direction.scale(FIRE_BEAM_SPEED));
        if (!arrived && head.distanceTo(impact) < head.distanceTo(nextHead)) {
            nextHead = impact;
            arrived = true;
        }

        SegmentImpact segmentImpact = firstSegmentImpact(level, caster, head, nextHead);
        boolean detonatedByHit = segmentImpact != null;
        if (detonatedByHit) {
            nextHead = segmentImpact.pos;
        }

        List<Vec3> segment = sampleSegment(head, nextHead);
        double power = 1.0D + 0.085D * Math.max(0.0D, Math.min(HOMING_MAX_CNT6, s.fireCnt6()));
        BeamSweep.apply(level, caster, segment, cfg.initialDamage() * power, 2.0D * power, cfg);
        VfxSystem.get().beam(level, segment, nextHead);
        s.setFireHead(nextHead);

        if (detonatedByHit || arrived) {
            detonate(level, caster, s, cfg, nextHead,
                    segmentImpact != null ? segmentImpact.kind : ImpactKind.GENERIC);
        }
    }

    private static void detonate(ServerLevel level, Entity caster, PiercingBloodState s,
                                 PiercingBloodConfig cfg, Vec3 impact) {
        detonate(level, caster, s, cfg, impact, ImpactKind.GENERIC);
    }

    private static void detonate(ServerLevel level, Entity caster, PiercingBloodState s,
                                 PiercingBloodConfig cfg, Vec3 impact, ImpactKind kind) {
        if (impact == null) {
            s.markEnd();
            return;
        }

        SoundRouter.shardHit(level, impact);
        if (kind == ImpactKind.BLOCK) {
            VfxSystem.get().blockImpact(level, impact, caster.getLookAngle());
        } else if (kind == ImpactKind.ENTITY) {
            VfxSystem.get().entityImpact(level, impact, caster.getLookAngle());
        } else {
            VfxSystem.get().hit(level, impact, caster.getLookAngle());
        }

        s.setFireImpact(impact);
        s.beginBurst(1);
        tickBurst(level, caster, s, cfg);
    }

    private static void tickBurst(ServerLevel level, Entity caster, PiercingBloodState s,
                                  PiercingBloodConfig cfg) {
        Vec3 impact = s.fireImpact();
        if (!(caster instanceof LivingEntity living) || impact == null) {
            s.markEnd();
            return;
        }

        Vec3 direction = s.fireDirection();
        if (direction == null || direction.lengthSqr() <= 1.0E-8D) {
            direction = safeLook(caster);
        }

        double cnt6 = Math.max(0.0D, Math.min(HOMING_MAX_CNT6, s.fireCnt6()));
        int count = Math.max(0, s.fireShards());
        if (count <= 0) {
            s.markEnd();
            return;
        }
        double searchRadius = s.fireRadius() > 0.0D
                ? s.fireRadius()
                : HOMING_SEARCH_RADIUS_BASE * (1.0D + 0.085D * cnt6);

        for (int i = 0; i < count; i++) {
            BloodShardEntity.spawnPiercingProjectile(level, living, impact, direction, searchRadius, cfg, cnt6);
        }

        int next = s.burstRemaining() - 1;
        s.setBurstRemaining(next);
        if (next <= 0) {
            s.markEnd();
        }
    }

    private static double cnt6FromCharge(int charge, PiercingBloodConfig cfg) {
        if (cfg.maxChargeTicks() <= 0) {
            return HOMING_MAX_CNT6;
        }
        double fraction = Math.min(1.0D, Math.max(0.0D, (double) charge / (double) cfg.maxChargeTicks()));
        return HOMING_MAX_CNT6 * fraction;
    }

    static int homingShardCount(int charge, PiercingBloodConfig cfg) {
        int raw = HOMING_MIN_SHARDS + consumedChargeOrbs(charge, cfg);
        return Math.max(0, Math.min(raw, CROUCH_MAX_SHARDS));
    }

    private static double searchRadiusFromCharge(int charge, PiercingBloodConfig cfg) {
        if (cfg == null) {
            return HOMING_SEARCH_RADIUS_BASE;
        }
        double fraction = cfg.maxChargeTicks() <= 0
                ? 1.0D
                : Math.min(1.0D, Math.max(0.0D, (double) charge / (double) cfg.maxChargeTicks()));
        return cfg.radiusMin() + (cfg.radiusMax() - cfg.radiusMin()) * fraction;
    }

    private static List<Vec3> sampleSegment(Vec3 a, Vec3 b) {
        List<Vec3> pts = new java.util.ArrayList<>();
        double len = a.distanceTo(b);
        int steps = Math.max(1, (int) Math.ceil(len / 0.5D));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            pts.add(a.add(b.subtract(a).scale(t)));
        }
        return pts;
    }

    private static SegmentImpact firstSegmentImpact(ServerLevel level, Entity caster, Vec3 from, Vec3 to) {
        if (level == null || caster == null || from == null || to == null || from.distanceToSqr(to) <= 1.0E-8D) {
            return null;
        }

        double blockDist = Double.MAX_VALUE;
        Vec3 blockImpact = null;
        if (isCollisionBlock(level, BlockPos.containing(from.x, from.y, from.z))) {
            blockImpact = from;
            blockDist = 0.0D;
        }
        BlockHitResult blockHit = level.clip(new ClipContext(
                from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, caster));
        if (blockHit != null && blockHit.getType() != HitResult.Type.MISS) {
            blockImpact = blockHit.getLocation();
            blockDist = from.distanceTo(blockImpact);
        } else if (blockImpact == null && isCollisionBlock(level, BlockPos.containing(to.x, to.y, to.z))) {
            blockImpact = to;
            blockDist = from.distanceTo(to);
        }

        Vec3 delta = to.subtract(from);
        double length = delta.length();
        Vec3 dir = delta.scale(1.0D / length);
        Vec3 entityImpact = null;
        double entityDist = Double.MAX_VALUE;
        double maxEntityDist = Math.min(length, blockDist);
        for (double d = 0.0D; d <= maxEntityDist; d += FIRE_ENTITY_STEP) {
            Vec3 point = from.add(dir.scale(d));
            AABB box = AABB.ofSize(point, FIRE_PROBE_SIZE, FIRE_PROBE_SIZE, FIRE_PROBE_SIZE);
            List<LivingEntity> hits = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e != null && e != caster && e.isAlive() && !e.isSpectator()
                            && LogicAttackProcedure.execute(level, caster, e)
                            && !LogicBetrayalProcedure.execute(level, caster, e));
            if (!hits.isEmpty()) {
                entityImpact = point;
                entityDist = d;
                break;
            }
        }

        if (entityImpact != null && entityDist <= blockDist) {
            return new SegmentImpact(entityImpact, ImpactKind.ENTITY);
        }
        if (blockImpact != null) {
            return new SegmentImpact(blockImpact, ImpactKind.BLOCK);
        }
        return null;
    }

    private static boolean isCollisionBlock(ServerLevel level, BlockPos pos) {
        return level != null && pos != null
                && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static final class SegmentImpact {
        final Vec3 pos;
        final ImpactKind kind;

        SegmentImpact(Vec3 pos, ImpactKind kind) {
            this.pos = pos;
            this.kind = kind;
        }
    }

    private enum ImpactKind {
        GENERIC,
        ENTITY,
        BLOCK
    }

    private static Vec3 safeLook(Entity caster) {
        Vec3 look = caster.getLookAngle();
        if (look != null && look.lengthSqr() > 1.0E-8D) {
            return look.normalize();
        }
        double yaw = Math.toRadians(caster.getYRot());
        return new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw)).normalize();
    }

    private static void chargeOrbs(ServerLevel level, Entity caster, PiercingBloodConfig cfg, int charge) {
        int consumed = consumedChargeOrbs(charge, cfg);
        int orbCount = chargeOrbCount(cfg);

        Vec3[] hands = NormalVariantHandler.handAnchors(caster);
        Vec3 handMid = NormalVariantHandler.handMidpoint(caster);
        VfxSystem.get().chargeOrbs(level, caster.position().add(0.0D, caster.getBbHeight() * 0.6D, 0.0D),
                hands, handMid, orbCount, consumed, ORB_DISTANCE, charge, cfg.maxChargeTicks());
    }

    static int consumedChargeOrbs(int charge, PiercingBloodConfig cfg) {
        int maxCharge = cfg != null ? cfg.maxChargeTicks() : 0;
        int orbCount = chargeOrbCount(cfg);
        if (maxCharge <= 0) {
            return orbCount;
        }
        double fraction = Math.min(1.0D, Math.max(0.0D, (double) charge / (double) maxCharge));
        return Math.max(0, Math.min(orbCount, (int) Math.floor(fraction * orbCount)));
    }

    static int chargeOrbCount(PiercingBloodConfig cfg) {
        return CROUCH_MAX_SHARDS;
    }

    private static int chargeForConsumedOrbs(int consumed, PiercingBloodConfig cfg) {
        int maxCharge = cfg != null ? Math.max(1, cfg.maxChargeTicks()) : 1;
        int orbCount = chargeOrbCount(cfg);
        int safeConsumed = Math.max(0, Math.min(orbCount, consumed));
        if (safeConsumed <= 0) {
            return 0;
        }
        return Math.max(1, (int) Math.ceil((double) safeConsumed * maxCharge / (double) orbCount));
    }

    static int chargeAfterConvergenceBonus(int charge, int consumedFocus, PiercingBloodConfig cfg) {
        if (consumedFocus <= 0) {
            return Math.max(0, charge);
        }
        int currentOrbs = consumedChargeOrbs(charge, cfg);
        int targetOrbs = Math.min(CROUCH_MAX_SHARDS,
                currentOrbs + consumedFocus * CONVERGENCE_CHARGE_ORBS);
        return Math.max(Math.max(0, charge), chargeForConsumedOrbs(targetOrbs, cfg));
    }

    private static void playFullChargeCue(ServerLevel level, Entity caster, PiercingBloodState state) {
        if (state.fullChargeFxPlayed()) {
            return;
        }
        VfxSystem.get().fullChargeBurst(level, caster);
        SoundRouter.playFullCharge(level, caster);
        state.markFullChargeFxPlayed();
    }

}
