package net.mcreator.jujutsucraft.addon.tenshadows.entity.ox;

import net.minecraft.util.Mth;

/** Server-side arithmetic for Piercing Ox's unbounded straight-line momentum. */
public final class OxMomentum {
    private static final int TICKS_PER_SECOND = 20;

    private OxMomentum() {
    }

    public static float updateDamageMultiplier(float currentMultiplier, float turnDegrees,
            float straightToleranceDegrees, float gainPercentPerSecond, float lossPercentPerDegree,
            float minimumPercent) {
        return updateDamageMultiplier(currentMultiplier, turnDegrees, straightToleranceDegrees,
                gainPercentPerSecond, lossPercentPerDegree, minimumPercent, true);
    }

    public static float updateDamageMultiplier(float currentMultiplier, float turnDegrees,
            float straightToleranceDegrees, float gainPercentPerSecond, float lossPercentPerDegree,
            float minimumPercent, boolean canGain) {
        float minimum = Math.max(50.0F, nonNegativeFinite(minimumPercent)) / 100.0F;
        float current = Math.max(minimum, finiteOr(currentMultiplier, 1.0F));
        float turn = Math.abs(finiteOr(turnDegrees, 180.0F));
        float tolerance = nonNegativeFinite(straightToleranceDegrees);
        if (turn <= tolerance) {
            if (!canGain) {
                return current;
            }
            // Intentionally unbounded: maintaining a straight charge must always keep rewarding the rider.
            double gained = current + nonNegativeFinite(gainPercentPerSecond)
                    / 100.0D / TICKS_PER_SECOND;
            return (float)Math.min(Float.MAX_VALUE, gained);
        }
        float retained = 1.0F - turn * nonNegativeFinite(lossPercentPerDegree) / 100.0F;
        return Math.max(minimum, current * Mth.clamp(retained, 0.0F, 1.0F));
    }

    public static double cePerSecond(double baseCePerSecond, int elapsedTicks,
            float growthPercentPerSecond) {
        double elapsedSeconds = Math.max(0, elapsedTicks) / (double)TICKS_PER_SECOND;
        double base = Double.isFinite(baseCePerSecond) ? Math.max(0.0D, baseCePerSecond) : 0.0D;
        double growth = elapsedSeconds * nonNegativeFinite(growthPercentPerSecond) / 100.0D;
        double result = base * (1.0D + growth);
        return Double.isFinite(result) ? result : Double.MAX_VALUE;
    }

    public static boolean madeForwardProgress(double deltaX, double deltaZ,
            double headingX, double headingZ, double expectedDistance, double requiredRatio) {
        if (!Double.isFinite(deltaX) || !Double.isFinite(deltaZ)
                || !Double.isFinite(headingX) || !Double.isFinite(headingZ)
                || !Double.isFinite(expectedDistance) || !Double.isFinite(requiredRatio)) {
            return false;
        }
        double headingLength = Math.sqrt(headingX * headingX + headingZ * headingZ);
        if (headingLength < 1.0E-6D || expectedDistance <= 1.0E-4D) {
            return false;
        }
        double projectedForward = (deltaX * headingX + deltaZ * headingZ) / headingLength;
        return projectedForward >= expectedDistance * Math.max(0.0D, requiredRatio);
    }

    /** Signed heading change from A/D only; forward/back input never creates diagonal drift. */
    public static float steeringDegrees(float strafeInput, float maxTurnDegrees) {
        float strafe = Mth.clamp(finiteOr(strafeInput, 0.0F), -1.0F, 1.0F);
        if (Math.abs(strafe) < 0.05F) {
            return 0.0F;
        }
        return strafe * nonNegativeFinite(maxTurnDegrees);
    }

    public static int trend(float turnDegrees, float straightToleranceDegrees,
            float gainPercentPerSecond, float lossPercentPerDegree) {
        return trend(turnDegrees, straightToleranceDegrees, gainPercentPerSecond,
                lossPercentPerDegree, true);
    }

    public static int trend(float turnDegrees, float straightToleranceDegrees,
            float gainPercentPerSecond, float lossPercentPerDegree, boolean canGain) {
        if (Math.abs(finiteOr(turnDegrees, 180.0F)) <= nonNegativeFinite(straightToleranceDegrees)) {
            return canGain && gainPercentPerSecond > 0.0F ? 1 : 0;
        }
        return lossPercentPerDegree > 0.0F ? -1 : 0;
    }

    private static float nonNegativeFinite(float value) {
        return Math.max(0.0F, finiteOr(value, 0.0F));
    }

    private static float finiteOr(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }
}
