package net.mcreator.jujutsucraft.addon.piercingblood;

import java.util.List;

import net.mcreator.jujutsucraft.addon.PiercingBloodFovPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Drives the reworked Piercing Blood Normal variant: a sustained, view-steered curving blood beam
 * that pierces blocks and entities, decays its damage over the hold, roots the caster, and zooms
 * the player camera (Requirements 4, 5, 6, 7, 8, 18).
 *
 * <p>Each tick, {@link #tick(ServerLevel, Entity, PiercingBloodState, PiercingBloodConfig, boolean)}:
 * <ol>
 *   <li>Increments the elapsed cast duration and ends the cast on release or once the configured
 *       maximum duration is reached (Requirements 4.1, 4.2, 4.3, Property 2).</li>
 *   <li>Advances the {@code Beam_Head} toward {@code handMidpoint + look × beamLength} with a
 *       per-tick catch-up lerp, and appends it to the rolling control-point ring (Requirements 5.1,
 *       5.2, 5.3, Properties 3, 4).</li>
 *   <li>Builds the Catmull-Rom beam samples from both hand anchors through the control points to the
 *       head via {@link BeamCurve} (Requirements 5.4, 5.5, 6.1, Properties 5, 6, 7).</li>
 *   <li>Computes this tick's decayed damage via {@link DamageDecay} (Requirement 7).</li>
 *   <li>Sweeps the samples with {@link BeamSweep}, piercing entities and carving terrain without
 *       terminating (Requirement 6, Property 8).</li>
 *   <li>Applies a high-amplifier {@link MobEffects#MOVEMENT_SLOWDOWN} each tick, sends the FOV zoom
 *       packet once for player casters, and emits the beam VFX (Requirements 8.1, 8.3, 8.4, 18).</li>
 * </ol>
 *
 * <p>All work runs server-side; the caller ({@code PiercingBloodController}) guarantees a
 * {@link ServerLevel}. The movement slowdown is deliberately short and reapplied every tick so it
 * expires naturally once the beam ends (Requirement 8.2).</p>
 */
final class NormalVariantHandler {

    /** Duration (ticks) of each reapplied movement slowdown; kept short so it expires on end. */
    private static final int SLOW_DURATION_TICKS = 10;

    /** Amplifier of the reapplied movement slowdown ("high-amplifier" root, Requirement 8.1). */
    private static final int SLOW_AMPLIFIER = 9;

    /** Maximum world-space distance the beam head may travel per tick while steering. */
    private static final double MAX_HEAD_STEP_BLOCKS = 3.0D;
    private static final double FOCUS_DAMAGE_FLOOR_BONUS = 0.20D;
    private static final double FOCUS_BLOCK_DAMAGE_MULTIPLIER = 1.20D;

    private NormalVariantHandler() {
    }

    /**
     * Advances the Normal variant by one tick.
     *
     * @param level   the authoritative server level
     * @param caster  the casting entity
     * @param s        the per-caster state view
     * @param cfg     the clamped configuration snapshot
     * @param holding whether the skill key is held this tick
     */
    static void tick(ServerLevel level, Entity caster, PiercingBloodState s, PiercingBloodConfig cfg,
                     boolean holding) {
        if (level == null || caster == null || s == null || cfg == null) {
            return;
        }

        if (!s.isNormalFiring()) {
            tickCharge(level, caster, s, cfg, holding);
            if (!s.isNormalFiring() || s.shouldEnd()) {
                return;
            }
        }

        tickFiring(level, caster, s, cfg, holding);
    }

    private static void tickCharge(ServerLevel level, Entity caster, PiercingBloodState s,
                                   PiercingBloodConfig cfg, boolean holding) {
        if (!holding) {
            s.markEnd();
            return;
        }

        int maxCharge = Math.max(1, cfg.maxChargeTicks());
        if (s.charge() == 0 && s.convergenceFocus() <= 0) {
            s.setConvergenceFocus(ConvergenceFocus.consume(level, caster, handMidpoint(caster), 2));
        }
        int focus = s.convergenceFocus();
        boolean divergentInstant = s.charge() == 0 && PiercingBloodState.consumeDivergentInstantCharge(caster);
        int charge = normalChargeAfterTick(s.charge(), maxCharge, focus, divergentInstant);
        s.setCharge(charge);

        double ceProgress = (double) charge / (double) maxCharge;
        double ceCost = PiercingBloodCe.rampedCostPerTick(cfg.normalHoldMaxCePerSecond(),
                ceProgress, focus, cfg);
        if (!PiercingBloodCe.spend(caster, ceCost)) {
            s.markEnd();
            return;
        }

        Vec3[] hands = handAnchors(caster);
        VfxSystem.get().normalCharge(level, caster, hands, charge, maxCharge);
        applySlow(caster);

        if (charge >= maxCharge) {
            playFullChargeCue(level, caster, s);
            s.beginNormalFiring();
        }
    }

    private static void tickFiring(ServerLevel level, Entity caster, PiercingBloodState s,
                                   PiercingBloodConfig cfg, boolean holding) {
        // 1. Duration + end conditions (Req 4.1-4.3, Property 2).
        int elapsed = s.incrementDuration();
        if (!holding || elapsed >= cfg.normalMaxDurationTicks()) {
            s.markEnd();
            return;
        }

        // 2. Advance the steered head with a per-tick catch-up lerp (Req 5.1, 5.2, 5.3).
        Vec3 origin = handMidpoint(caster);
        int focus = s.convergenceFocus();
        double ceProgress = cfg.normalMaxDurationTicks() <= 0
                ? 1.0D
                : (double) elapsed / (double) cfg.normalMaxDurationTicks();
        double ceCost = PiercingBloodCe.rampedCostPerTick(cfg.normalHoldMaxCePerSecond(), ceProgress, focus, cfg);
        if (!PiercingBloodCe.spend(caster, ceCost)) {
            s.markEnd();
            return;
        }

        Vec3 safeLook = safeLook(caster);
        Vec3 desiredOffset = safeLook.scale(cfg.beamLengthBlocks());
        Vec3 previousOffset = s.headPoint();
        Vec3 offset = steerHeadOffset(previousOffset, desiredOffset, cfg.catchUpFactor());
        s.setHeadPoint(offset);
        Vec3 head = origin.add(offset);

        // 3. Build one continuous line from the clasped hand midpoint to the head.
        Vec3[] hands = new Vec3[] { origin };
        List<Vec3> samples = BeamCurve.sample(hands, java.util.Collections.emptyList(), head,
                cfg.beamLengthBlocks());

        // 4. Damage decay for this tick (Req 7).
        double floor = focus > 0
                ? Math.min(1.0D, cfg.damageFloorFraction() + FOCUS_DAMAGE_FLOOR_BONUS * focus)
                : cfg.damageFloorFraction();
        double damage = DamageDecay.value(cfg.initialDamage(), floor,
                elapsed, cfg.normalMaxDurationTicks());

        // 5. Walk samples: pierce entities + carve terrain, never terminating (Req 6, Property 8).
        if (focus > 0) {
            BeamSweep.apply(level, caster, samples, damage,
                    damage * 0.1D * FOCUS_BLOCK_DAMAGE_MULTIPLIER, cfg);
        } else {
            BeamSweep.apply(level, caster, samples, damage, cfg);
        }

        // 6. Root the caster each tick (Req 8.1, 8.2).
        applySlow(caster);

        // 7. Zoom the player camera once per activation (Req 8.3, 8.4).
        if (caster instanceof ServerPlayer player && !s.fovSent()) {
            PiercingBloodFovPacket.setZoom(player, cfg.fovZoom());
            s.setFovSent(true);
        }

        // 8. Beam visuals (Req 18.1-18.3).
        VfxSystem.get().beam(level, samples, head);
    }

    static int normalChargeStep(int convergenceFocus) {
        return convergenceFocus >= 1 ? 2 : 1;
    }

    static int normalChargeAfterTick(int currentCharge, int maxCharge, int convergenceFocus,
                                     boolean divergentInstant) {
        int safeMax = Math.max(1, maxCharge);
        if (divergentInstant || convergenceFocus >= 2) {
            return safeMax;
        }
        return Math.min(Math.max(0, currentCharge) + normalChargeStep(convergenceFocus), safeMax);
    }

    /**
     * Applies the high-amplifier movement slowdown for this tick. Guarded on {@link LivingEntity}
     * since only living entities carry mob effects; a non-living caster simply skips the root.
     */
    private static void applySlow(Entity caster) {
        if (caster instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    SLOW_DURATION_TICKS, SLOW_AMPLIFIER, false, false));
        }
    }

    static Vec3 steerHeadOffset(Vec3 previousOffset, Vec3 desiredOffset, double catchUpFactor) {
        Vec3 previous = previousOffset != null ? previousOffset : Vec3.ZERO;
        Vec3 steered = previous.lerp(desiredOffset, Math.max(0.0D, Math.min(1.0D, catchUpFactor)));
        Vec3 delta = steered.subtract(previous);
        double distance = delta.length();
        if (distance <= MAX_HEAD_STEP_BLOCKS || distance <= 1.0E-8D) {
            return steered;
        }
        return previous.add(delta.scale(MAX_HEAD_STEP_BLOCKS / distance));
    }

    private static Vec3 safeLook(Entity caster) {
        Vec3 look = caster.getLookAngle();
        if (look != null && look.lengthSqr() > 1.0E-8D) {
            return look.normalize();
        }
        double yawFallback = Math.toRadians(caster.getYRot());
        return new Vec3(-Math.sin(yawFallback), 0.0D, Math.cos(yawFallback)).normalize();
    }

    private static void playFullChargeCue(ServerLevel level, Entity caster, PiercingBloodState state) {
        if (state.fullChargeFxPlayed()) {
            return;
        }
        VfxSystem.get().fullChargeBurst(level, caster);
        SoundRouter.playFullCharge(level, caster);
        state.markFullChargeFxPlayed();
    }

    /**
     * Computes the caster's two hand anchors (left, right) using the base skill's anchor math from
     * the design Research Notes: {@code yaw = toRadians(yRot + 90)}, {@code pitch = toRadians(xRot)},
     * offset by {@code ±(0.6 + width)} perpendicular to the look yaw so blood emanates from both
     * hands (Requirement 5.5).
     */
    static Vec3[] handAnchors(Entity caster) {
        Vec3 look = caster.getLookAngle();
        if (look == null || look.lengthSqr() <= 1.0E-8D) {
            double yawFallback = Math.toRadians(caster.getYRot());
            look = new Vec3(-Math.sin(yawFallback), 0.0D, Math.cos(yawFallback));
        }
        look = look.normalize();

        double width = caster.getBbWidth();
        double reach = 0.6D + width;

        Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
        if (horizontal.lengthSqr() <= 1.0E-8D) {
            double yawFallback = Math.toRadians(caster.getYRot());
            horizontal = new Vec3(-Math.sin(yawFallback), 0.0D, Math.cos(yawFallback));
        }
        horizontal = horizontal.normalize();
        Vec3 rightDir = new Vec3(-horizontal.z, 0.0D, horizontal.x);

        Vec3 mid = caster.position()
                .add(0.0D, caster.getBbHeight() * 0.74D, 0.0D)
                .add(look.scale(reach));
        double sideOffset = 0.18D + width * 0.20D;

        Vec3 left = mid.subtract(rightDir.scale(sideOffset));
        Vec3 right = mid.add(rightDir.scale(sideOffset));
        return new Vec3[] {left, right};
    }

    /** @return the midpoint between the two hand anchors, used as the beam-head origin (Req 5.1). */
    static Vec3 handMidpoint(Entity caster) {
        Vec3[] hands = handAnchors(caster);
        return hands[0].add(hands[1]).scale(0.5);
    }
}
