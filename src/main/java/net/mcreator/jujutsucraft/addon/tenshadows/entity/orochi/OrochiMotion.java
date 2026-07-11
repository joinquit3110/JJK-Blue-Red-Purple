package net.mcreator.jujutsucraft.addon.tenshadows.entity.orochi;

/** Pure movement bounds shared by the runtime entity and regression tests. */
public final class OrochiMotion {
    public static final int AXIS_X = 0;
    public static final int AXIS_Y = 1;
    public static final int AXIS_Z = 2;
    private OrochiMotion() {
    }

    public static int lungeTimeout(double distance, double speed) {
        return Math.max(30,
                (int)Math.ceil(Math.max(0.0D, distance) / Math.max(0.15D, speed)) + 40);
    }

    public static int orthogonalLungeTimeout(double dx, double dy, double dz, double speed) {
        double manhattanDistance = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
        return Math.max(30,
                (int)Math.ceil(manhattanDistance / Math.max(0.15D, speed)) + 40);
    }

    /** Keeps each readable Manhattan run long enough to see, without turning into a rigid beam. */
    public static double readableRunLength(double remainingAxisDistance) {
        return Math.min(1.75D, Math.max(0.0D, remainingAxisDistance));
    }

    /** Long lunges accelerate, then ease down as the head closes on the victim. */
    public static double distanceScaledSpeed(double baseSpeed, double initialDistance, double remainingDistance) {
        double safeBase = Math.max(0.15D, baseSpeed);
        double initialBoost = Math.min(0.38D, Math.max(0.0D, initialDistance) / 96.0D);
        double remainingBoost = Math.min(0.28D, Math.max(0.0D, remainingDistance) / 120.0D);
        return Math.min(1.95D, safeBase * (1.0D + initialBoost + remainingBoost));
    }

    /** Triangle wave creates readable alternating perpendicular runs instead of a rigid line. */
    public static double zigZag(int tick, int periodTicks) {
        int period = Math.max(4, periodTicks);
        double phase = Math.PI * 2.0D * tick / period;
        return Math.asin(Math.sin(phase)) * (2.0D / Math.PI);
    }

    /** Picks a remaining world axis, preferring a meaningful 90-degree turn from the last run. */
    public static int chooseOrthogonalAxis(double dx, double dy, double dz, int lastAxis) {
        double[] magnitude = {Math.abs(dx), Math.abs(dy), Math.abs(dz)};
        int largest = magnitude[AXIS_X] >= magnitude[AXIS_Y]
                ? (magnitude[AXIS_X] >= magnitude[AXIS_Z] ? AXIS_X : AXIS_Z)
                : (magnitude[AXIS_Y] >= magnitude[AXIS_Z] ? AXIS_Y : AXIS_Z);
        double largestMagnitude = magnitude[largest];
        if (lastAxis >= AXIS_X && lastAxis <= AXIS_Z && largestMagnitude > 1.0E-6D) {
            int alternative = -1;
            double alternativeMagnitude = 0.0D;
            for (int axis = AXIS_X; axis <= AXIS_Z; axis++) {
                if (axis != lastAxis && magnitude[axis] > alternativeMagnitude) {
                    alternative = axis;
                    alternativeMagnitude = magnitude[axis];
                }
            }
            if (alternative >= 0 && alternativeMagnitude >= largestMagnitude * 0.22D) {
                return alternative;
            }
        }
        return largest;
    }
}
