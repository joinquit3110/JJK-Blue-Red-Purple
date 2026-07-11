package net.mcreator.jujutsucraft.addon.piercingblood;

/**
 * Pure, Minecraft-free particle budget accumulator used by {@link ParticleVfxBackend} to enforce
 * the per-effect emission cap (Requirement 20.1, Property 17).
 *
 * <p>A fresh instance is created per semantic VFX call and seeded with the configured budget. Each
 * intended emission is routed through {@link #take(int)}, which grants at most the remaining budget
 * and never grants a negative amount. Because the remaining budget only ever decreases and is never
 * exceeded, the sum of everything {@link #take(int)} grants over the instance's lifetime is bounded
 * by the initial budget — the exact guarantee Property 17 asserts.</p>
 *
 * <p>Having this logic in an isolated, dependency-free class lets the budget invariant be
 * property-tested directly, without a live {@code ServerLevel}.</p>
 */
final class EmissionBudget {

    private int remaining;

    /**
     * @param budget the initial per-effect budget; negative values are treated as zero
     */
    EmissionBudget(int budget) {
        this.remaining = Math.max(0, budget);
    }

    /**
     * Grants up to {@code desired} particles, bounded by the remaining budget, and consumes the
     * granted amount.
     *
     * @param desired the number of particles the caller would like to emit
     * @return the number actually granted: {@code 0} when {@code desired <= 0} or the budget is
     *         exhausted, otherwise {@code min(desired, remaining)}
     */
    int take(int desired) {
        if (desired <= 0 || remaining <= 0) {
            return 0;
        }
        int granted = Math.min(desired, remaining);
        remaining -= granted;
        return granted;
    }

    /** @return the particles still available in this budget. */
    int remaining() {
        return remaining;
    }
}
