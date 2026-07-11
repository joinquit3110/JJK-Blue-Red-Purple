package net.mcreator.jujutsucraft.addon.tenshadows.net;

import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsMove;

public final class TenShadowsClientState {
    private static volatile int[] cooldowns = new int[0];
    private static volatile boolean offensive;
    private static volatile int aimMode;
    private static volatile String label = "";
    private static volatile long receivedAtNanos;

    private TenShadowsClientState() {
    }

    public static void accept(TenShadowsSyncPacket packet) {
        cooldowns = packet.cooldowns().clone();
        offensive = packet.offensive();
        aimMode = packet.aimMode();
        label = packet.label();
        receivedAtNanos = System.nanoTime();
    }

    public static int[] cooldowns() {
        int elapsed = elapsedTicks();
        int[] decayed = cooldowns.clone();
        for (int i = 0; i < decayed.length; i++) {
            decayed[i] = Math.max(0, decayed[i] - elapsed);
        }
        return decayed;
    }

    public static int remaining(TenShadowsMove move) {
        if (move == null || move.ordinal() >= cooldowns.length) {
            return 0;
        }
        return Math.max(0, cooldowns[move.ordinal()] - elapsedTicks());
    }

    public static boolean offensive() {
        return offensive;
    }

    public static int aimMode() {
        return aimMode;
    }

    public static String label() {
        return label;
    }

    public static boolean fresh() {
        return receivedAtNanos != 0L && System.nanoTime() - receivedAtNanos < 1_500_000_000L;
    }

    private static int elapsedTicks() {
        if (receivedAtNanos == 0L) {
            return 0;
        }
        return (int)Math.min(Integer.MAX_VALUE, Math.max(0L, System.nanoTime() - receivedAtNanos) / 50_000_000L);
    }
}
