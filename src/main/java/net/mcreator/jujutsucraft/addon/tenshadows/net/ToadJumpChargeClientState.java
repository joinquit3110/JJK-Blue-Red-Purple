package net.mcreator.jujutsucraft.addon.tenshadows.net;

/** Client cache for the server-authoritative ridden Toad jump charge. */
public final class ToadJumpChargeClientState {
    private static volatile int percent;

    private ToadJumpChargeClientState() {
    }

    public static void accept(int value) {
        percent = Math.max(0, Math.min(100, value));
    }

    /** The rail follows the server state so movement hops cannot create a false local reset. */
    public static void tick(boolean ridingToad) {
        if (!ridingToad) {
            reset();
        }
    }

    public static int percent() {
        return percent;
    }

    public static void reset() {
        percent = 0;
    }
}
