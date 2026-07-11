package net.mcreator.jujutsucraft.addon.piercingblood;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Vector-space guidance for blood shards. */
final class ShardGuidance {
    static final double LAUNCH_SPEED = 3.35D;
    static final double CRUISE_SPEED = 1.28D;
    static final double LOST_SPEED = 0.92D;

    private static final double THRUST_DECAY_TICKS = 5.5D;
    private static final double STEERING_MEMORY = 0.58D;
    private static final double STEERING_RESPONSE = 0.42D;
    private static final double BASE_LATERAL_ACCEL = 0.16D;
    private static final double CHARGE_LATERAL_ACCEL = 0.05D;
    private static final double LEAD_FRACTION = 0.65D;
    private static final double MAX_LEAD_TICKS = 7.0D;

    private ShardGuidance() {
    }

    static Step pursue(Vec3 currentHeading, Vec3 steeringMemory, Vec3 projectilePos,
                       Vec3 targetCenter, Vec3 targetVelocity, int age, double chargePower) {
        Vec3 current = safeDirection(currentHeading);
        Vec3 memory = finiteOrZero(steeringMemory);
        Vec3 target = finiteOrZero(targetCenter);
        Vec3 velocity = finiteOrZero(targetVelocity);
        double distance = target.distanceTo(projectilePos);
        double speed = speedAtAge(age);
        double leadTicks = Mth.clamp(distance / Math.max(0.5D, speed) * LEAD_FRACTION,
                0.0D, MAX_LEAD_TICKS);
        Vec3 desired = safeDirection(target.add(velocity.scale(leadTicks)).subtract(projectilePos));

        double forwardShare = Mth.clamp(current.dot(desired), -1.0D, 1.0D);
        Vec3 lateralError = desired.subtract(current.scale(forwardShare));
        Vec3 nextMemory = memory.scale(STEERING_MEMORY).add(lateralError.scale(STEERING_RESPONSE));
        double chargeFraction = Mth.clamp(chargePower / 5.0D, 0.0D, 1.0D);
        nextMemory = clampLength(nextMemory, BASE_LATERAL_ACCEL + CHARGE_LATERAL_ACCEL * chargeFraction);
        Vec3 nextHeading = safeDirection(current.add(nextMemory));
        return new Step(nextHeading, nextMemory, speed);
    }

    static Step loiter(Vec3 currentHeading, Vec3 steeringMemory, Vec3 projectilePos,
                       Vec3 origin, double radius, int age, int seed) {
        Vec3 current = safeDirection(currentHeading);
        Vec3 memory = finiteOrZero(steeringMemory);
        Vec3 radial = projectilePos.subtract(origin);
        double distance = radial.length();
        Vec3 radialDir = distance > 1.0E-8D ? radial.scale(1.0D / distance) : new Vec3(1.0D, 0.0D, 0.0D);
        Vec3 tangent = new Vec3(-radialDir.z, 0.0D, radialDir.x);
        double preferredRadius = Math.max(3.5D, radius * 0.62D);
        double radialError = Mth.clamp((preferredRadius - distance) / preferredRadius, -1.25D, 1.25D);
        double phase = seed * 0.754877666D + age * 0.19D;
        Vec3 desired = tangent.scale(0.74D)
                .add(radialDir.scale(radialError * 0.32D))
                .add(0.0D, Math.sin(phase) * 0.08D, 0.0D);
        Vec3 nextMemory = memory.scale(0.66D).add(safeDirection(desired).subtract(current).scale(0.18D));
        nextMemory = clampLength(nextMemory, 0.14D);
        return new Step(safeDirection(current.add(nextMemory)), nextMemory, LOST_SPEED);
    }

    static double speedAtAge(int age) {
        return CRUISE_SPEED + (LAUNCH_SPEED - CRUISE_SPEED)
                * Math.exp(-Math.max(0, age) / THRUST_DECAY_TICKS);
    }

    static Vec3 safeDirection(Vec3 direction) {
        Vec3 safe = finiteOrZero(direction);
        return safe.lengthSqr() > 1.0E-8D ? safe.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
    }

    private static Vec3 finiteOrZero(Vec3 value) {
        if (value == null || !Double.isFinite(value.x) || !Double.isFinite(value.y) || !Double.isFinite(value.z)) {
            return Vec3.ZERO;
        }
        return value;
    }

    private static Vec3 clampLength(Vec3 value, double maxLength) {
        double length = value.length();
        return length > maxLength && length > 1.0E-8D ? value.scale(maxLength / length) : value;
    }

    record Step(Vec3 heading, Vec3 steeringMemory, double speed) {
    }
}
