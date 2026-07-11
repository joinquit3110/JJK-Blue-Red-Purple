package net.mcreator.jujutsucraft.addon.tenshadows.client;

/** Pure formatting and layout helpers for the Toad jump-charge rail. */
public final class ToadJumpChargeDisplay {
    private ToadJumpChargeDisplay() {
    }

    public static int clampPercent(int percent) {
        return Math.max(0, Math.min(100, percent));
    }

    public static int filledWidth(int availableWidth, int percent) {
        int width = Math.max(0, availableWidth);
        return Math.round(width * clampPercent(percent) / 100.0F);
    }

    public static String label(int percent) {
        return "JUMP " + clampPercent(percent) + "%";
    }
}
