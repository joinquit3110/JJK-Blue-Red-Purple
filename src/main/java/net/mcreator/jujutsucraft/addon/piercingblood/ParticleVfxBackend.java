package net.mcreator.jujutsucraft.addon.piercingblood;

import java.util.List;

import net.mcreator.jujutsucraft.procedures.ParticleGeneratorProcedure;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Default {@link VfxSystem} backend: translates each semantic VFX request into custom-particle
 * emissions via {@link ServerLevel#sendParticles} for the custom head/impact particles and the
 * base mod's red particle line for the moving blood body.
 *
 * <p>Every semantic call ({@link #beam}, {@link #chargeConverge}, {@link #hit}) is bounded by a
 * shared per-effect particle budget (default {@code 64}, matching the {@code Particle_Budget}
 * rule default). The backend guarantees that the total number of particles emitted for a single
 * semantic request never exceeds the current {@link #getBudget() budget} (Requirement 20.1,
 * Property 17). Counts are accumulated through {@link Emitter}, which clamps every emission to the
 * remaining budget and refuses further emissions once the budget is exhausted.</p>
 *
 * <p>All emission runs server-side; {@link ServerLevel#sendParticles} broadcasts to nearby
 * clients. The interface intentionally exposes no particle types or counts, so this backend can be
 * replaced wholesale without touching gameplay code.</p>
 */
public final class ParticleVfxBackend implements VfxSystem {

    /** The default, singleton backend returned by {@link VfxSystem#get()}. */
    public static final ParticleVfxBackend INSTANCE = new ParticleVfxBackend();

    /** Default per-effect particle budget, matching the {@code Particle_Budget} rule default. */
    public static final int DEFAULT_BUDGET = 64;

    /** Current per-effect particle budget; capped so no single semantic call exceeds it. */
    private static volatile int budget = DEFAULT_BUDGET;

    private static final DustParticleOptions SHARD_TRAIL_DUST =
            new DustParticleOptions(new Vector3f(0.62F, 0.015F, 0.045F), 0.92F);
    private static final DustParticleOptions BLOOD_CORE_DUST =
            new DustParticleOptions(new Vector3f(0.62F, 0.0F, 0.0F), 1.25F);

    private ParticleOptions redDust() {
        return SHARD_TRAIL_DUST;
    }

    private ParticleOptions coreDust() {
        return BLOOD_CORE_DUST;
    }

    private ParticleOptions bloodGlow() {
        return PiercingBloodParticles.BLOOD_GLOW.get();
    }

    private ParticleOptions impactFlash() {
        return PiercingBloodParticles.BLOOD_IMPACT_FLASH.get();
    }

    private ParticleOptions entityImpactParticle() {
        return PiercingBloodParticles.BLOOD_ENTITY_IMPACT.get();
    }

    private ParticleOptions blockImpactParticle() {
        return PiercingBloodParticles.BLOOD_BLOCK_IMPACT.get();
    }

    /**
     * Sets the per-effect particle budget. Non-positive values are clamped to {@code 0}, which
     * disables all emission.
     *
     * @param newBudget the maximum particles a single semantic call may emit
     */
    public static void setBudget(int newBudget) {
        budget = Math.max(0, newBudget);
    }

    /** @return the current per-effect particle budget. */
    public static int getBudget() {
        return budget;
    }

    @Override
    public void beam(ServerLevel level, List<Vec3> samples, Vec3 head) {
        if (level == null) {
            return;
        }
        Emitter emitter = new Emitter(level, budget);

        // Base-mod red particle line drawn as a dense polyline. The span count scales with the
        // particle budget so long curves do not break into isolated chunks.
        if (samples != null && samples.size() >= 2) {
            int segments = samples.size() - 1;
            int maxLines = Math.min(segments, Math.max(0, budget - 6));
            for (int line = 0; line < maxLines && emitter.hasBudget(); line++) {
                int i0 = Math.min(segments - 1,
                        (int) Math.floor((double) line * segments / Math.max(1, maxLines)));
                int i1 = Math.min(samples.size() - 1,
                        Math.max(i0 + 1, (int) Math.ceil((double) (line + 1) * segments / Math.max(1, maxLines))));
                Vec3 a = samples.get(i0);
                Vec3 b = samples.get(i1);
                if (a == null || b == null) {
                    continue;
                }
                int count = emitter.reserve(1);
                if (count > 0) {
                    emitBaseBloodLine(level, a, b, count, 7.0D);
                }
            }
        }

        if (samples != null && !samples.isEmpty() && emitter.hasBudget()) {
            Vec3 origin = samples.get(0);
            if (origin != null) {
                emitter.emit(coreDust(), origin, 1, 0.004D, 0.004D, 0.004D, 0.0D);
            }
        }

        // Match the crouch shard language at the beam head with direction-aware dust instead of
        // the old blood_arrow billboard, which could only face the camera and appeared vertical.
        if (head != null && emitter.hasBudget()) {
            emitShardRibbon(emitter, head, beamDirection(samples, head));
        }
    }

    @Override
    public void chargeConverge(ServerLevel level, Vec3[] handAnchors) {
        if (level == null || handAnchors == null) {
            return;
        }
        Emitter emitter = new Emitter(level, budget);

        // blood_glow visibly streaming inward toward each hand anchor (Req 10.1, 10.2). Rather than
        // scattering particles randomly around the hand (which reads as "random"), we spawn each
        // particle on a ring a fixed distance out and give it a directed velocity pointing at the
        // hand, so the whole burst converges uniformly. Vanilla treats a count of 0 as "use dx/dy/dz
        // as the particle velocity", so directed emission is one particle per call.
        final int ringPoints = 6;
        final double ringRadius = 1.1;
        for (Vec3 anchor : handAnchors) {
            if (anchor == null) {
                continue;
            }
            for (int i = 0; i < ringPoints && emitter.hasBudget(); i++) {
                double a = (Math.PI * 2.0 * i) / ringPoints + level.getGameTime() * 0.3;
                // Spawn point on a ring around the hand (slight vertical wobble for volume).
                Vec3 spawn = anchor.add(
                        Math.cos(a) * ringRadius,
                        Math.sin(a * 1.5) * ringRadius * 0.4,
                        Math.sin(a) * ringRadius);
                // Velocity directed from the spawn point back toward the hand.
                Vec3 vel = anchor.subtract(spawn).scale(0.25);
                emitter.emitDirected(bloodGlow(), spawn, vel);
            }
        }
    }

    @Override
    public void normalCharge(ServerLevel level, Entity caster, Vec3[] hands, int charge, int maxCharge) {
        if (level == null || caster == null || hands == null || hands.length < 2) {
            return;
        }
        Emitter emitter = new Emitter(level, budget);
        Vec3 center = caster.position().add(0.0D, caster.getBbHeight() * 0.62D, 0.0D);
        Vec3 look = flatLook(caster);
        Vec3 back = look.scale(-1.0D);
        Vec3 right = new Vec3(-look.z, 0.0D, look.x).normalize();
        double side = 0.64D + caster.getBbWidth() * 0.35D;
        double rear = 1.05D + caster.getBbWidth() * 0.25D;
        double lift = 0.18D + Math.sin(charge * 0.16D) * 0.04D;
        Vec3 leftClump = center.add(back.scale(rear)).subtract(right.scale(side)).add(0.0D, lift, 0.0D);
        Vec3 rightClump = center.add(back.scale(rear)).add(right.scale(side)).add(0.0D, lift, 0.0D);

        double progress = maxCharge <= 0 ? 1.0D : clamp01((double) charge / (double) maxCharge);
        emitNormalClump(emitter, leftClump, charge, 0, progress);
        emitNormalClump(emitter, rightClump, charge, 1, progress);
        emitHandStream(emitter, leftClump, hands[0], charge, 0);
        emitHandStream(emitter, rightClump, hands[1], charge, 1);
    }

    @Override
    public void fullChargeBurst(ServerLevel level, Entity caster) {
        if (level == null || caster == null) {
            return;
        }
        Emitter emitter = new Emitter(level, budget);
        Vec3 center = caster.position().add(0.0D, caster.getBbHeight() * 0.52D, 0.0D);
        emitter.emit(ParticleTypes.EXPLOSION, center, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        emitter.emit(bloodGlow(), center, 10, 0.35D, 0.45D, 0.35D, 0.02D);
        int ring = 12;
        for (int i = 0; i < ring && emitter.hasBudget(); i++) {
            double a = (Math.PI * 2.0D * i) / ring;
            Vec3 at = center.add(Math.cos(a) * 0.9D, Math.sin(a * 2.0D) * 0.12D,
                    Math.sin(a) * 0.9D);
            emitter.emit(i % 2 == 0 ? coreDust() : redDust(),
                    at, 1, 0.02D, 0.02D, 0.02D, 0.0D);
        }
    }

    @Override
    public void hit(ServerLevel level, Vec3 pos, Vec3 slashDir) {
        if (level == null || pos == null) {
            return;
        }
        Emitter emitter = new Emitter(level, budget);

        Vec3 dir = (slashDir != null && slashDir.lengthSqr() > 1.0e-6) ? slashDir.normalize() : new Vec3(0.0, 1.0, 0.0);

        if (emitter.hasBudget()) {
            emitter.emit(impactFlash(), pos, 1, 0.0, 0.0, 0.0, 0.0);
        }
        emitImpactFlecks(emitter, pos, dir, 4, 0.18D);
    }

    @Override
    public void entityImpact(ServerLevel level, Vec3 pos, Vec3 slashDir) {
        if (level == null || pos == null) {
            return;
        }
        Emitter emitter = new Emitter(level, budget);
        Vec3 dir = (slashDir != null && slashDir.lengthSqr() > 1.0E-6D)
                ? slashDir.normalize()
                : new Vec3(0.0D, 1.0D, 0.0D);
        emitter.emit(entityImpactParticle(), pos, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        emitImpactFlecks(emitter, pos, dir, 5, 0.20D);
    }

    @Override
    public void blockImpact(ServerLevel level, Vec3 pos, Vec3 slashDir) {
        if (level == null || pos == null) {
            return;
        }
        Emitter emitter = new Emitter(level, budget);
        Vec3 dir = (slashDir != null && slashDir.lengthSqr() > 1.0E-6D)
                ? slashDir.normalize()
                : new Vec3(0.0D, 1.0D, 0.0D);
        emitter.emit(blockImpactParticle(), pos, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        emitImpactFlecks(emitter, pos, dir, 6, 0.16D);
    }

    @Override
    public void chargeOrbs(ServerLevel level, Vec3 center, Vec3[] hands, Vec3 handMid,
                           int orbCount, int consumed, double distance, int charge, int maxCharge) {
        if (level == null || center == null || hands == null || handMid == null || orbCount <= 0) {
            return;
        }
        Emitter emitter = new Emitter(level, budget);
        int travelTicks = 16;
        int safeMaxCharge = Math.max(1, maxCharge);
        Vec3 destination = handMid;
        double chargeProgress = clamp01((double) charge / (double) safeMaxCharge);

        for (int i = 0; i < orbCount && emitter.hasBudget(); i++) {
            Vec3 rest = frontOrbPosition(center, destination, distance, i, charge);

            int consumeStart = Math.max(1, (int) Math.ceil(((double) (i + 1) * safeMaxCharge) / orbCount));
            int travelAge = charge - consumeStart;
            if (i < consumed && travelAge >= 0 && travelAge < travelTicks) {
                double t = smoothStep((travelAge + 1.0D) / travelTicks);
                double prevT = smoothStep(Math.max(0.0D, travelAge / (double) travelTicks));
                Vec3 arcPoint = chargeArc(rest, destination, t, i);
                Vec3 prevPoint = chargeArc(rest, destination, prevT, i);
                Vec3 vel = arcPoint.subtract(prevPoint).scale(0.70D);
                emitArcDust(emitter, prevPoint, arcPoint, 5);
                if (emitter.hasBudget()) {
                    emitter.emitDirected(bloodGlow(), arcPoint, vel);
                }
            } else if (i >= consumed) {
                emitter.emit(bloodGlow(), rest, 2, 0.018, 0.018, 0.018, 0.0);
            } else {
                // Already consumed: it reached the hands on a previous threshold and stays hidden.
            }
        }

        emitChargeCore(emitter, destination, consumed, orbCount, chargeProgress, charge);
    }

    private static Vec3 frontOrbPosition(Vec3 center, Vec3 destination, double distance, int index, int charge) {
        double yaw = hash01(index, 1) * Math.PI * 2.0D
                + Math.sin((charge + index * 11.0D) * 0.025D) * 0.22D;
        double radius = distance * (0.52D + hash01(index, 2) * 0.46D);
        double height = -1.05D + hash01(index, 3) * 3.25D
                + Math.sin((charge + index * 7.0D) * 0.11D) * 0.18D;
        double squash = 0.82D + hash01(index, 4) * 0.36D;
        return center.add(Math.cos(yaw) * radius, height, Math.sin(yaw) * radius * squash);
    }

    private static double hash01(int index, int salt) {
        double v = Math.sin((index + 1) * 12.9898D + salt * 78.233D) * 43758.5453D;
        return v - Math.floor(v);
    }

    private static Vec3 flatLook(Entity caster) {
        Vec3 look = caster != null ? caster.getLookAngle() : null;
        Vec3 horizontal = look != null ? new Vec3(look.x, 0.0D, look.z) : Vec3.ZERO;
        if (horizontal.lengthSqr() <= 1.0E-8D) {
            double yaw = Math.toRadians(caster != null ? caster.getYRot() : 0.0F);
            horizontal = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        return horizontal.normalize();
    }

    private void emitNormalClump(Emitter emitter, Vec3 center, int charge, int side, double progress) {
        if (emitter == null || center == null) {
            return;
        }
        int motes = 3 + (int) Math.ceil(progress * 4.0D);
        double radius = 0.08D + progress * 0.10D;
        for (int i = 0; i < motes && emitter.hasBudget(); i++) {
            double a = i * 2.399963229728653D + charge * 0.19D + side * Math.PI;
            Vec3 at = center.add(Math.cos(a) * radius, Math.sin(a * 1.7D) * radius * 0.55D,
                    Math.sin(a) * radius);
            emitter.emit(i % 3 == 0 ? coreDust() : bloodGlow(),
                    at, 1, 0.006D, 0.006D, 0.006D, 0.0D);
        }
    }

    private void emitHandStream(Emitter emitter, Vec3 from, Vec3 hand, int charge, int side) {
        if (emitter == null || from == null || hand == null) {
            return;
        }
        Vec3 toHand = hand.subtract(from);
        double length = toHand.length();
        if (length <= 1.0E-6D) {
            return;
        }
        Vec3 dir = toHand.scale(1.0D / length);
        int beads = 4;
        for (int i = 0; i < beads && emitter.hasBudget(); i++) {
            double phase = ((charge * 0.22D + i * 0.23D + side * 0.5D) % 1.0D + 1.0D) % 1.0D;
            Vec3 at = from.lerp(hand, phase);
            Vec3 vel = dir.scale(0.18D + 0.03D * i);
            emitter.emitDirected(i % 2 == 0 ? bloodGlow() : redDust(), at, vel);
        }
    }

    /**
     * Point along a deterministic, per-orb cubic curve from {@code from} to {@code to}. The seeded
     * control points make every charge orb take a different route while staying stable across ticks.
     */
    private static Vec3 chargeArc(Vec3 from, Vec3 to, double t, int seed) {
        double clamped = Math.max(0.0D, Math.min(1.0D, t));
        Vec3 dir = to.subtract(from);
        double len = dir.length();
        if (len < 1.0e-6) {
            return from;
        }
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 side = dir.cross(up);
        if (side.lengthSqr() < 1.0e-6) {
            side = new Vec3(1, 0, 0);
        }
        side = side.normalize();
        Vec3 upBow = up.scale(0.45D + (seed % 3) * 0.25D);
        Vec3 sideBow = side.scale((((seed & 1) == 0) ? 1.0D : -1.0D) * (0.7D + (seed % 4) * 0.18D));
        Vec3 p1 = from.add(dir.scale(0.28D)).add(sideBow).add(upBow);
        Vec3 p2 = from.add(dir.scale(0.72D)).add(sideBow.reverse().scale(0.65D)).add(upBow.scale(((seed & 2) == 0) ? -0.4D : 0.35D));
        return cubic(from, p1, p2, to, clamped);
    }

    private static Vec3 cubic(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double inv = 1.0D - t;
        return p0.scale(inv * inv * inv)
                .add(p1.scale(3.0D * inv * inv * t))
                .add(p2.scale(3.0D * inv * t * t))
                .add(p3.scale(t * t * t));
    }

    private static double smoothStep(double t) {
        double clamped = Math.max(0.0D, Math.min(1.0D, t));
        return clamped * clamped * (3.0D - 2.0D * clamped);
    }

    @Override
    public void shardTrail(ServerLevel level, Vec3 pos, Vec3 velocity) {
        if (level == null || pos == null) {
            return;
        }
        Emitter emitter = new Emitter(level, budget);

        Vec3 vel = (velocity != null) ? velocity : Vec3.ZERO;
        double speed = vel.length();
        Vec3 dir = (speed > 1.0e-6) ? vel.scale(1.0 / speed) : new Vec3(0.0, 0.0, 1.0);
        emitShardRibbon(emitter, pos, dir);
    }

    @Override
    public void shardTrailSegment(ServerLevel level, Vec3 from, Vec3 to, Vec3 velocity) {
        if (level == null || from == null || to == null) {
            return;
        }

        Vec3 travel = to.subtract(from);
        double distance = travel.length();
        if (distance < 1.0E-5D) {
            shardTrail(level, to, velocity);
            return;
        }

        Emitter emitter = new Emitter(level, budget);
        Vec3 dir = travel.scale(1.0D / distance);
        emitShardRibbon(emitter, to, dir);
    }

    private void emitBaseBloodLine(ServerLevel level, Vec3 from, Vec3 to, int count, double speed) {
        if (level == null || from == null || to == null || count <= 0) {
            return;
        }
        ParticleGeneratorProcedure.execute(level, 0.0D, count, 1.0D, speed,
                from.x, to.x, from.y, to.y, from.z, to.z,
                "jujutsucraft:particle_red");
    }

    private void emitShardRibbon(Emitter emitter, Vec3 head, Vec3 dir) {
        if (emitter == null || head == null || dir == null || !emitter.hasBudget()) {
            return;
        }
        Vec3 safe = dir.lengthSqr() > 1.0E-8D ? dir.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        Vec3[] basis = perpendicularBasis(safe);
        for (int i = 0; i < 5 && emitter.hasBudget(); i++) {
            double t = i / 4.0D;
            double distance = 0.18D + 1.18D * t * t;
            double ribbon = Math.sin(t * Math.PI * 2.0D) * 0.075D * (1.0D - t * 0.35D);
            Vec3 at = head.subtract(safe.scale(distance)).add(basis[0].scale(ribbon));
            emitter.emit(redDust(), at, 1, 0.008D, 0.003D, 0.008D, 0.0D);
        }
    }

    private static Vec3 beamDirection(List<Vec3> samples, Vec3 head) {
        if (samples != null && samples.size() >= 2) {
            for (int i = samples.size() - 1; i > 0; i--) {
                Vec3 current = samples.get(i);
                Vec3 previous = samples.get(i - 1);
                if (current != null && previous != null) {
                    Vec3 dir = current.subtract(previous);
                    if (dir.lengthSqr() > 1.0E-8D) {
                        return dir.normalize();
                    }
                }
            }
        }
        if (head != null && samples != null) {
            for (int i = samples.size() - 1; i >= 0; i--) {
                Vec3 sample = samples.get(i);
                if (sample != null && sample != head) {
                    Vec3 dir = head.subtract(sample);
                    if (dir.lengthSqr() > 1.0E-8D) {
                        return dir.normalize();
                    }
                }
            }
        }
        return new Vec3(0.0D, 0.0D, 1.0D);
    }

    private void emitImpactFlecks(Emitter emitter, Vec3 pos, Vec3 dir, int count, double spread) {
        if (emitter == null || pos == null || dir == null || count <= 0) {
            return;
        }
        Vec3[] basis = perpendicularBasis(dir);
        Vec3 side = basis[0];
        Vec3 lift = basis[1];
        for (int i = 0; i < count && emitter.hasBudget(); i++) {
            double angle = (Math.PI * 2.0D * i) / count + (i * 0.41D);
            Vec3 radial = side.scale(Math.cos(angle)).add(lift.scale(Math.sin(angle))).normalize();
            Vec3 at = pos.add(radial.scale(spread * (0.45D + i * 0.08D))).add(dir.scale(0.03D * i));
            emitter.emit(redDust(), at, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private void emitArcDust(Emitter emitter, Vec3 from, Vec3 to, int count) {
        if (emitter == null || from == null || to == null || count <= 0) {
            return;
        }
        for (int i = 0; i < count && emitter.hasBudget(); i++) {
            double t = count == 1 ? 1.0D : (double) i / (double) (count - 1);
            Vec3 at = from.lerp(to, t);
            emitter.emit(redDust(), at, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private void emitChargeCore(Emitter emitter, Vec3 handMid, int consumed, int orbCount,
                                       double chargeProgress, int charge) {
        if (emitter == null || handMid == null || orbCount <= 0 || !emitter.hasBudget()) {
            return;
        }
        double consumedProgress = clamp01((double) consumed / (double) orbCount);
        double progress = Math.max(consumedProgress, chargeProgress * 0.65D);
        int motes = 1 + (int) Math.ceil(progress * 9.0D);
        double radius = 0.035D + progress * 0.24D;
        for (int i = 0; i < motes && emitter.hasBudget(); i++) {
            double a = i * 2.399963229728653D + charge * 0.13D;
            double y = ((i % 5) - 2) * radius * 0.22D + Math.sin(charge * 0.17D + i) * radius * 0.12D;
            Vec3 at = handMid.add(Math.cos(a) * radius, y, Math.sin(a) * radius);
            emitter.emit(i % 3 == 0 ? coreDust() : bloodGlow(),
                    at, 1, 0.006D, 0.006D, 0.006D, 0.0D);
        }
    }

    private static double clamp01(double value) {
        return Math.max(0.0D, Math.min(1.0D, value));
    }

    private static Vec3[] perpendicularBasis(Vec3 dir) {
        Vec3 safe = dir != null && dir.lengthSqr() > 1.0E-8D ? dir.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 up = Math.abs(safe.y) > 0.82D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = safe.cross(up);
        if (side.lengthSqr() < 1.0E-8D) {
            side = new Vec3(1.0D, 0.0D, 0.0D);
        }
        side = side.normalize();
        Vec3 lift = side.cross(safe);
        if (lift.lengthSqr() < 1.0E-8D) {
            lift = new Vec3(0.0D, 1.0D, 0.0D);
        } else {
            lift = lift.normalize();
        }
        return new Vec3[] {side, lift};
    }

    /**
     * Budget-aware particle emitter for a single semantic call. Tracks how many particles remain
     * and clamps every {@link #emit} to the remaining budget, guaranteeing the total emitted count
     * never exceeds the starting budget (Property 17).
     */
    private static final class Emitter {
        private final ServerLevel level;
        private int remaining;

        Emitter(ServerLevel level, int budget) {
            this.level = level;
            this.remaining = Math.max(0, budget);
        }

        boolean hasBudget() {
            return remaining > 0;
        }

        int reserve(int requested) {
            if (remaining <= 0 || requested <= 0) {
                return 0;
            }
            int reserved = Math.min(requested, remaining);
            remaining -= reserved;
            return reserved;
        }

        void emit(ParticleOptions particle, Vec3 at, int count, double dx, double dy, double dz, double speed) {
            if (particle == null || at == null || remaining <= 0 || count <= 0) {
                return;
            }
            int toEmit = Math.min(count, remaining);
            level.sendParticles(particle, at.x, at.y, at.z, toEmit, dx, dy, dz, speed);
            remaining -= toEmit;
        }

        /**
         * Emits a single particle at {@code at} with an explicit velocity {@code vel}. Vanilla
         * interprets a particle count of {@code 0} as "use the (dx, dy, dz) arguments as the
         * particle's velocity and speed 1", which is how a directed, non-scattered particle is
         * produced. Counts against the shared budget as one particle.
         */
        void emitDirected(ParticleOptions particle, Vec3 at, Vec3 vel) {
            if (particle == null || at == null || vel == null || remaining <= 0) {
                return;
            }
            level.sendParticles(particle, at.x, at.y, at.z, 0, vel.x, vel.y, vel.z, 1.0);
            remaining -= 1;
        }
    }
}
