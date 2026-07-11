package net.mcreator.jujutsucraft.addon.tenshadows.client;

/** Pure formatting and unbounded-meter helpers for the Piercing Ox ride HUD. */
public final class OxMomentumDisplay {
    public static final float MIN_MULTIPLIER = 0.5F;

    private OxMomentumDisplay() {
    }

    public static String formatPercent(int percent) {
        return Math.max(50, percent) + "%";
    }

    public static String trendSuffix(int trend) {
        if (trend > 0) {
            return " +";
        }
        if (trend < 0) {
            return " -";
        }
        return "";
    }

    /**
     * Maps 50%-100% linearly to the left half and unbounded growth asymptotically to the right half.
     * The exact percentage remains the authoritative readout, while the rail never needs an artificial cap.
     */
    public static float railPosition(float multiplier) {
        float safe = Float.isFinite(multiplier) ? Math.max(MIN_MULTIPLIER, multiplier) : 1.0F;
        if (safe <= 1.0F) {
            return safe - MIN_MULTIPLIER;
        }
        return 1.0F - MIN_MULTIPLIER / safe;
    }
}
