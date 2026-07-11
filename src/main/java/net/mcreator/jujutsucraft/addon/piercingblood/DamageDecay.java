package net.mcreator.jujutsucraft.addon.piercingblood;

/**
 * Pure math module for the Piercing Blood rework's Normal variant damage taper.
 *
 * <p>Computes a non-increasing linear decay of the beam damage from an initial value
 * toward a configured floor (a fraction of the initial value) over a maximum duration,
 * holding at the floor once the linear ramp crosses it and never dropping below it.
 *
 * <p>This class has no Minecraft-runtime dependency and is deterministic, so it can be
 * unit- and property-tested in isolation.
 *
 * <p>Requirements: 7.1, 7.2, 7.4 (Property 9 — "Damage decays linearly to a clamped floor").
 */
public final class DamageDecay {

    private DamageDecay() {
    }

    /**
     * Computes the beam damage for a given tick of the cast.
     *
     * <p>Let {@code floor = floorFraction * initial}. The result is the linear
     * interpolation from {@code initial} at {@code elapsedTicks == 0} toward
     * {@code floor} at {@code elapsedTicks == maxTicks}, clamped so it never falls
     * below {@code floor}. For {@code elapsedTicks >= maxTicks} the value holds at
     * {@code floor}. The result is non-increasing in {@code elapsedTicks}.
     *
     * @param initial       the initial (undecayed) damage at the start of the cast
     * @param floorFraction the fraction of {@code initial} that damage decays toward,
     *                      clamped to {@code [0, 1]}
     * @param elapsedTicks  the elapsed cast duration in ticks; negative values are
     *                      treated as {@code 0}
     * @param maxTicks      the maximum cast duration in ticks over which the linear
     *                      decay reaches the floor; non-positive values collapse the
     *                      result to the floor
     * @return the decayed damage value, always in {@code [floor, initial]}
     */
    public static double value(double initial, double floorFraction, int elapsedTicks, int maxTicks) {
        double fraction = clamp01(floorFraction);
        double floor = initial * fraction;

        // Without a positive ramp window the damage is immediately at the floor.
        if (maxTicks <= 0) {
            return floor;
        }

        int elapsed = Math.max(0, elapsedTicks);

        // Linear ramp from `initial` (elapsed == 0) toward `floor` (elapsed == maxTicks).
        double progress = (double) elapsed / (double) maxTicks;
        double linear = initial - (initial - floor) * progress;

        // Hold at the floor once the ramp crosses it (and past maxTicks); never below.
        return Math.max(linear, floor);
    }

    private static double clamp01(double v) {
        if (v < 0.0) {
            return 0.0;
        }
        if (v > 1.0) {
            return 1.0;
        }
        return v;
    }
}
