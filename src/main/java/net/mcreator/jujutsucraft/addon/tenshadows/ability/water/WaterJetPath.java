package net.mcreator.jujutsucraft.addon.tenshadows.ability.water;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.phys.Vec3;

/** Samples the elastic, rippling path used only by Piercing Water. */
final class WaterJetPath {
    private static final double SAMPLE_SPACING = 0.65D;
    private static final int MAX_SAMPLES = 128;

    private WaterJetPath() {
    }

    static List<Vec3> sample(Vec3 origin, Vec3 head, Vec3 headVelocity, int tick, double maxLength) {
        Vec3 travel = head.subtract(origin);
        double distance = Math.min(Math.max(0.0D, maxLength), travel.length());
        if (distance <= 1.0E-8D) {
            return List.of(origin, head);
        }

        Vec3 forward = travel.normalize();
        Vec3 clippedHead = origin.add(forward.scale(distance));
        Vec3 axis = Math.abs(forward.y) > 0.84D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = forward.cross(axis).normalize();
        Vec3 lift = side.cross(forward).normalize();
        Vec3 velocity = headVelocity == null ? Vec3.ZERO : headVelocity;
        Vec3 lateralVelocity = velocity.subtract(forward.scale(velocity.dot(forward)));
        int segments = Math.min(MAX_SAMPLES - 1, Math.max(2, (int) Math.ceil(distance / SAMPLE_SPACING)));
        double waveAmplitude = Math.min(0.58D, 0.08D + distance * 0.009D);

        List<Vec3> points = new ArrayList<>(segments + 1);
        for (int i = 0; i <= segments; i++) {
            double t = (double) i / (double) segments;
            double envelope = Math.sin(Math.PI * t);
            double phase = tick * 0.21D + t * Math.PI * 5.0D;
            Vec3 bend = lateralVelocity.scale(0.20D * t * (1.0D - t));
            Vec3 ripple = side.scale(Math.sin(phase) * waveAmplitude * envelope)
                    .add(lift.scale(Math.cos(phase * 0.73D) * waveAmplitude * 0.38D * envelope));
            points.add(origin.lerp(clippedHead, t).add(bend).add(ripple));
        }
        points.set(0, origin);
        points.set(points.size() - 1, clippedHead);
        return points;
    }
}
