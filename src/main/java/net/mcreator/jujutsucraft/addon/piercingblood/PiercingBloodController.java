package net.mcreator.jujutsucraft.addon.piercingblood;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;

/**
 * Per-tick orchestrator for the reworked Piercing Blood skill.
 *
 * <p>This is the addon-side entry point reached from {@code PiercingBloodProcedureMixin} once the
 * {@code Rework_Toggle} game rule is enabled and the base procedure has been cancelled. It is a
 * stateless singleton: all per-cast state lives in the caster's persistent data via
 * {@link PiercingBloodState}, and all tunables are snapshotted per tick via
 * {@link PiercingBloodConfig}.</p>
 *
 * <p>Each invocation of {@link #tick(LevelAccessor, double, double, double, Entity)}:
 * <ol>
 *   <li>Guards on {@link ServerLevel} so every world-mutating action runs server-side only
 *       (Requirement 1.5).</li>
 *   <li>Loads the per-caster {@link PiercingBloodState} and the clamped
 *       {@link PiercingBloodConfig}.</li>
 *   <li>On the first tick of an activation, latches the variant from the caster's sneak state and
 *       plays the start clap exactly once (Requirements 1.2, 1.3, 3.1, 3.2, Property 1).</li>
 *   <li>Dispatches to {@link NormalVariantHandler} or {@link CrouchVariantHandler} based on the
 *       latched variant, passing the current hold state from {@link SkillInput#isHeld(Entity)}.</li>
 *   <li>Finalizes cleanup via {@link PiercingBloodState#end(ServerLevel, Entity)} when the handler
 *       has requested the activation end (Requirements 4.2, 8.2).</li>
 * </ol>
 *
 * <p>Because the sneak state is read only when a fresh activation begins and then latched for that
 * activation, a mid-cast crouch toggle never swaps variants (Requirement 1.3, 3.2).</p>
 */
public final class PiercingBloodController {

    private PiercingBloodController() {
    }

    /**
     * Advances the reworked Piercing Blood skill by one tick for the given caster.
     *
     * @param world  the level the skill is executing in
     * @param x      the base procedure's x argument (unused; head origin is derived from the caster)
     * @param y      the base procedure's y argument (unused)
     * @param z      the base procedure's z argument (unused)
     * @param caster the entity executing the skill
     */
    public static void tick(LevelAccessor world, double x, double y, double z, Entity caster) {
        // Server authority: all reworked logic (damage, terrain, spawns, effects) is server-side.
        if (!(world instanceof ServerLevel level) || caster == null) {
            return; // Requirement 1.5
        }

        PiercingBloodState state = PiercingBloodState.of(caster);
        PiercingBloodConfig cfg = PiercingBloodConfig.read(caster);
        ParticleVfxBackend.setBudget(cfg.particleBudget());

        // First tick of a fresh activation: latch the variant from the sneak state and clap once.
        if (!state.isActive()) {
            state.begin(selectVariant(caster)); // latch variant (Req 1.2, 1.3)
        }
        if (!state.clapPlayed()) {
            SoundRouter.playStartClap(level, caster); // once per activation (Req 3.1, 3.2, Property 1)
            state.markClapPlayed();
        }

        boolean holding = SkillInput.isHeld(caster); // hold/release bridge over the base sustain

        switch (state.variant()) {
            case NORMAL -> NormalVariantHandler.tick(level, caster, state, cfg, holding);
            case CROUCH -> CrouchVariantHandler.tick(level, caster, state, cfg, holding);
        }

        if (state.shouldEnd()) {
            state.end(level, caster); // cleanup (Req 4.2, 8.2)
        }
    }

    /**
     * Selects the variant for a fresh activation from the caster's sneak state: crouching casters
     * get the Crouch variant, everyone else gets the Normal variant (Requirement 1.3). Non-living
     * casters (which cannot sneak) default to the Normal variant.
     *
     * @param caster the entity beginning the skill
     * @return the variant to latch for this activation
     */
    static PiercingBloodState.Variant selectVariant(Entity caster) {
        boolean sneaking = caster instanceof LivingEntity living && living.isShiftKeyDown();
        return sneaking ? PiercingBloodState.Variant.CROUCH : PiercingBloodState.Variant.NORMAL;
    }
}
