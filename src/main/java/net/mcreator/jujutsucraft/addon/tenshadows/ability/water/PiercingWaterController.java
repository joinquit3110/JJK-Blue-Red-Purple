package net.mcreator.jujutsucraft.addon.tenshadows.ability.water;

import java.util.List;
import net.mcreator.jujutsucraft.addon.PiercingBloodFovPacket;
import net.mcreator.jujutsucraft.addon.piercingblood.DamageDecay;
import net.mcreator.jujutsucraft.addon.piercingblood.PiercingBloodConfig;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsCosts;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsMove;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsPlayerAnimations;
import net.mcreator.jujutsucraft.init.JujutsucraftModAttributes;
import net.mcreator.jujutsucraft.procedures.PlayAnimationProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.phys.Vec3;

/** Elastic water channel with isolated state and water-only presentation hooks. */
public final class PiercingWaterController {
    private static final String KEY_ACTIVE = "jjkbrp_ts_pw_active";
    private static final String KEY_FIRING = "jjkbrp_ts_pw_firing";
    private static final String KEY_CHARGE = "jjkbrp_ts_pw_charge";
    private static final String KEY_DURATION = "jjkbrp_ts_pw_duration";
    private static final String KEY_HEAD_X = "jjkbrp_ts_pw_head_x";
    private static final String KEY_HEAD_Y = "jjkbrp_ts_pw_head_y";
    private static final String KEY_HEAD_Z = "jjkbrp_ts_pw_head_z";
    private static final String KEY_HEAD_VX = "jjkbrp_ts_pw_head_vx";
    private static final String KEY_HEAD_VY = "jjkbrp_ts_pw_head_vy";
    private static final String KEY_HEAD_VZ = "jjkbrp_ts_pw_head_vz";
    private static final String KEY_FOV = "jjkbrp_ts_pw_fov";
    private static final double MAX_HEAD_ACCELERATION = 0.82D;
    private static final double MAX_HEAD_SPEED = 2.65D;
    private static final double HEAD_DAMPING = 0.32D;

    private PiercingWaterController() {
    }

    public enum EndReason {
        RELEASED,
        CE_EMPTY,
        DURATION,
        CANCELLED,
        CASTER_INVALID
    }

    public enum Phase {
        INACTIVE,
        CHARGING,
        FIRING
    }

    public record Config(int piercingBloodChargeTicks, int chargePercent, int maxDurationTicks, double beamLength,
                         double catchUpFactor, double initialDamage, double damageFloorFraction,
                         double blockDamageRatio, double maxCePerSecond, int particleBudget,
                         int cooldownTicks, float fovZoom) {
        public static final Config DEFAULT = new Config(80, 67, 100, 60.0D, 0.35D, 20.0D,
                0.25D, 0.10D, 20.0D, 64, 160, 0.72F);

        public Config {
            piercingBloodChargeTicks = Math.max(1, piercingBloodChargeTicks);
            chargePercent = Math.max(1, chargePercent);
            maxDurationTicks = Math.max(1, maxDurationTicks);
            beamLength = Math.max(1.0D, beamLength);
            catchUpFactor = clamp01(catchUpFactor);
            initialDamage = Math.max(0.0D, initialDamage);
            damageFloorFraction = clamp01(damageFloorFraction);
            blockDamageRatio = Math.max(0.0D, blockDamageRatio);
            maxCePerSecond = Math.max(0.0D, maxCePerSecond);
            particleBudget = Math.max(1, particleBudget);
            cooldownTicks = Math.max(0, cooldownTicks);
            fovZoom = (float) Math.max(0.1D, Math.min(1.0D, fovZoom));
        }

        /** Defaults to 2/3 of Piercing Blood and remains server-tunable through the gamerule HUD. */
        public int waterChargeTicks() {
            return Math.max(1, (int) Math.ceil(piercingBloodChargeTicks * chargePercent / 100.0D));
        }

        public static Config fromPiercingBlood(LivingEntity caster, int cooldownTicks) {
            PiercingBloodConfig blood = PiercingBloodConfig.read(caster);
            return new Config(blood.maxChargeTicks(),
                    TenShadowsRules.value(caster, TenShadowsRules.WATER_CHARGE_PERCENT, 67),
                    blood.normalMaxDurationTicks(), blood.beamLengthBlocks(),
                    blood.catchUpFactor(), blood.initialDamage(), blood.damageFloorFraction(), 0.10D,
                    blood.normalHoldMaxCePerSecond(), blood.particleBudget(), cooldownTicks, blood.fovZoom());
        }

        private static double clamp01(double value) {
            return Math.max(0.0D, Math.min(1.0D, value));
        }
    }

    public interface Callbacks extends PiercingWaterSweep.Hooks {
        Callbacks NO_COST = new Callbacks() {
            @Override
            public boolean spendCe(LivingEntity caster, double amount) {
                return true;
            }
        };

        /** Core owns the actual CE capability mutation and insufficient-CE messaging. */
        boolean spendCe(LivingEntity caster, double amount);

        default void onStart(LivingEntity caster) {
        }

        default void startCooldown(LivingEntity caster, int cooldownTicks) {
        }

        default void onEnd(LivingEntity caster, EndReason reason) {
        }
    }

    public record TickResult(Phase phase, boolean started, boolean ended, EndReason endReason,
                             int chargeTicks, int durationTicks) {
    }

    /** Latches an activation without touching the base Piercing Blood state or technique selection. */
    public static boolean begin(LivingEntity caster) {
        if (caster == null || !(caster.level() instanceof ServerLevel level) || !caster.isAlive()
                || isActive(caster) || !TenShadowsRules.enabled(caster, TenShadowsRules.PIERCING_WATER)) {
            return false;
        }
        begin(caster, integratedCallbacks(), WaterEffects.DEFAULT, level);
        return true;
    }

    /** Ready-to-wire living tick using synchronized crouch input, gamerules, CE and cooldown services. */
    public static TickResult tick(LivingEntity caster) {
        if (caster == null || !(caster.level() instanceof ServerLevel level)) {
            return new TickResult(Phase.INACTIVE, false, false, null, 0, 0);
        }
        CompoundTag data = caster.getPersistentData();
        long now = level.getGameTime();
        boolean held = caster instanceof ServerPlayer
                ? (now - data.getLong(TenShadowsData.KEY_INPUT_TICK) <= 5L
                        ? data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH) : caster.isShiftKeyDown())
                : data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH);
        PiercingBloodConfig blood = PiercingBloodConfig.read(caster);
        Config config = new Config(blood.maxChargeTicks(),
                TenShadowsRules.value(caster, TenShadowsRules.WATER_CHARGE_PERCENT, 67),
                blood.normalMaxDurationTicks(),
                blood.beamLengthBlocks(), blood.catchUpFactor(),
                blood.initialDamage() * TenShadowsRules.value(caster, TenShadowsRules.WATER_DAMAGE_PERCENT, 100) / 100.0D,
                blood.damageFloorFraction(), 0.10D,
                TenShadowsRules.value(caster, TenShadowsRules.WATER_DRAIN, blood.normalHoldMaxCePerSecond()),
                blood.particleBudget(), TenShadowsRules.value(caster, TenShadowsRules.WATER_CD, 160),
                blood.fovZoom());
        return tick(level, caster, held, config, integratedCallbacks(), WaterEffects.DEFAULT);
    }

    public static TickResult tick(ServerLevel level, LivingEntity caster, boolean held, Config config,
                                  Callbacks callbacks, WaterEffects effects) {
        Config cfg = config == null ? Config.DEFAULT : config;
        Callbacks hooks = callbacks == null ? Callbacks.NO_COST : callbacks;
        WaterEffects vfx = effects == null ? WaterEffects.DEFAULT : effects;
        if (level == null || caster == null || !caster.isAlive()) {
            if (caster != null && isActive(caster)) {
                finish(level, caster, cfg, hooks, vfx, EndReason.CASTER_INVALID);
            }
            return new TickResult(Phase.INACTIVE, false, true, EndReason.CASTER_INVALID, 0, 0);
        }

        CompoundTag data = caster.getPersistentData();
        boolean started = false;
        if (!data.getBoolean(KEY_ACTIVE)) {
            if (!held) {
                return new TickResult(Phase.INACTIVE, false, false, null, 0, 0);
            }
            begin(caster, hooks, vfx, level);
            started = true;
        }
        if (!held) {
            finish(level, caster, cfg, hooks, vfx, EndReason.RELEASED);
            return new TickResult(Phase.INACTIVE, started, true, EndReason.RELEASED, 0, 0);
        }
        maintainClaspedHands(level, caster);

        if (!data.getBoolean(KEY_FIRING)) {
            int maxCharge = cfg.waterChargeTicks();
            int charge = Math.min(maxCharge, data.getInt(KEY_CHARGE) + 1);
            data.putInt(KEY_CHARGE, charge);
            double progress = charge / (double) maxCharge;
            if (!hooks.spendCe(caster, rampedCe(cfg.maxCePerSecond(), progress))) {
                finish(level, caster, cfg, hooks, vfx, EndReason.CE_EMPTY);
                return new TickResult(Phase.INACTIVE, started, true, EndReason.CE_EMPTY, charge, 0);
            }
            applyRoot(caster);
            Vec3[] hands = handAnchors(caster);
            vfx.charge(level, caster, behindBackOrbs(caster, charge), hands, charge, maxCharge,
                    cfg.particleBudget());
            if (charge >= maxCharge) {
                data.putBoolean(KEY_FIRING, true);
                data.putInt(KEY_DURATION, 0);
                data.putDouble(KEY_HEAD_X, 0.0D);
                data.putDouble(KEY_HEAD_Y, 0.0D);
                data.putDouble(KEY_HEAD_Z, 0.0D);
                data.putDouble(KEY_HEAD_VX, 0.0D);
                data.putDouble(KEY_HEAD_VY, 0.0D);
                data.putDouble(KEY_HEAD_VZ, 0.0D);
                vfx.fullCharge(level, caster);
            } else {
                return new TickResult(Phase.CHARGING, started, false, null, charge, 0);
            }
            // Fall through so the water jet begins on the charge-completion tick.
        }

        int duration = data.getInt(KEY_DURATION) + 1;
        data.putInt(KEY_DURATION, duration);
        if (duration >= cfg.maxDurationTicks()) {
            finish(level, caster, cfg, hooks, vfx, EndReason.DURATION);
            return new TickResult(Phase.INACTIVE, started, true, EndReason.DURATION,
                    data.getInt(KEY_CHARGE), duration);
        }
        double durationProgress = duration / (double) cfg.maxDurationTicks();
        if (!hooks.spendCe(caster, rampedCe(cfg.maxCePerSecond(), durationProgress))) {
            finish(level, caster, cfg, hooks, vfx, EndReason.CE_EMPTY);
            return new TickResult(Phase.INACTIVE, started, true, EndReason.CE_EMPTY,
                    data.getInt(KEY_CHARGE), duration);
        }

        Vec3 origin = handMidpoint(caster);
        Vec3 desired = safeLook(caster).scale(cfg.beamLength());
        Vec3 previous = new Vec3(data.getDouble(KEY_HEAD_X), data.getDouble(KEY_HEAD_Y),
                data.getDouble(KEY_HEAD_Z));
        Vec3 previousVelocity = new Vec3(data.getDouble(KEY_HEAD_VX), data.getDouble(KEY_HEAD_VY),
                data.getDouble(KEY_HEAD_VZ));
        JetStep jet = limitJet(stepJet(previous, previousVelocity, desired, cfg.catchUpFactor()), cfg.beamLength());
        Vec3 offset = jet.offset();
        data.putDouble(KEY_HEAD_X, offset.x);
        data.putDouble(KEY_HEAD_Y, offset.y);
        data.putDouble(KEY_HEAD_Z, offset.z);
        data.putDouble(KEY_HEAD_VX, jet.velocity().x);
        data.putDouble(KEY_HEAD_VY, jet.velocity().y);
        data.putDouble(KEY_HEAD_VZ, jet.velocity().z);
        Vec3 head = origin.add(offset);
        List<Vec3> samples = WaterJetPath.sample(origin, head, jet.velocity(), duration, cfg.beamLength());
        double damage = DamageDecay.value(cfg.initialDamage(), cfg.damageFloorFraction(), duration,
                cfg.maxDurationTicks());
        PiercingWaterSweep.apply(level, caster, samples, damage, damage * cfg.blockDamageRatio(), hooks, vfx);
        applyRoot(caster);
        if (caster instanceof ServerPlayer player && !data.getBoolean(KEY_FOV)) {
            PiercingBloodFovPacket.setZoom(player, cfg.fovZoom());
            data.putBoolean(KEY_FOV, true);
        }
        vfx.beam(level, caster, samples, head, cfg.particleBudget());
        return new TickResult(Phase.FIRING, started, false, null, data.getInt(KEY_CHARGE), duration);
    }

    public static void cancel(ServerLevel level, LivingEntity caster, Config config, Callbacks callbacks,
                              WaterEffects effects) {
        if (caster != null && isActive(caster)) {
            finish(level, caster, config == null ? Config.DEFAULT : config,
                    callbacks == null ? Callbacks.NO_COST : callbacks,
                    effects == null ? WaterEffects.DEFAULT : effects, EndReason.CANCELLED);
        }
    }

    public static boolean isActive(LivingEntity caster) {
        return caster != null && caster.getPersistentData().getBoolean(KEY_ACTIVE);
    }

    public static Phase phase(LivingEntity caster) {
        if (!isActive(caster)) {
            return Phase.INACTIVE;
        }
        return caster.getPersistentData().getBoolean(KEY_FIRING) ? Phase.FIRING : Phase.CHARGING;
    }

    private static void begin(LivingEntity caster, Callbacks callbacks, WaterEffects effects,
                              ServerLevel level) {
        CompoundTag data = caster.getPersistentData();
        clearState(data);
        data.putBoolean(KEY_ACTIVE, true);
        data.putInt(KEY_CHARGE, 0);
        data.putInt(KEY_DURATION, 0);
        callbacks.onStart(caster);
        effects.start(level, caster);
        maintainClaspedHands(level, caster);
    }

    private static void finish(ServerLevel level, LivingEntity caster, Config config, Callbacks callbacks,
                               WaterEffects effects, EndReason reason) {
        if (caster instanceof ServerPlayer player) {
            PiercingBloodFovPacket.clearZoom(player);
        }
        clearState(caster.getPersistentData());
        effects.end(level, caster, reason);
        TenShadowsPlayerAnimations.playRelease(caster, "piercing_water_release", 8);
        callbacks.startCooldown(caster, config.cooldownTicks());
        callbacks.onEnd(caster, reason);
    }

    private static void clearState(CompoundTag data) {
        data.remove(KEY_ACTIVE);
        data.remove(KEY_FIRING);
        data.remove(KEY_CHARGE);
        data.remove(KEY_DURATION);
        data.remove(KEY_HEAD_X);
        data.remove(KEY_HEAD_Y);
        data.remove(KEY_HEAD_Z);
        data.remove(KEY_HEAD_VX);
        data.remove(KEY_HEAD_VY);
        data.remove(KEY_HEAD_VZ);
        data.remove(KEY_FOV);
    }

    private static double rampedCe(double maxCePerSecond, double progress) {
        return Math.max(0.0D, maxCePerSecond) / 20.0D * Math.max(0.0D, Math.min(1.0D, progress));
    }

    private static JetStep stepJet(Vec3 previous, Vec3 velocity, Vec3 desired, double catchUp) {
        double response = 0.08D + 0.18D * Math.max(0.0D, Math.min(1.0D, catchUp));
        Vec3 acceleration = desired.subtract(previous).scale(response).subtract(velocity.scale(HEAD_DAMPING));
        acceleration = clampLength(acceleration, MAX_HEAD_ACCELERATION);
        Vec3 nextVelocity = clampLength(velocity.add(acceleration), MAX_HEAD_SPEED);
        Vec3 error = desired.subtract(previous);
        if (error.lengthSqr() < 0.0025D && nextVelocity.lengthSqr() < 0.0025D) {
            return new JetStep(desired, Vec3.ZERO);
        }
        return new JetStep(previous.add(nextVelocity), nextVelocity);
    }

    private static Vec3 clampLength(Vec3 value, double maxLength) {
        double length = value.length();
        return length > maxLength && length > 1.0E-8D ? value.scale(maxLength / length) : value;
    }

    private static JetStep limitJet(JetStep jet, double maxLength) {
        double length = jet.offset().length();
        if (length <= maxLength || length <= 1.0E-8D) {
            return jet;
        }
        Vec3 normal = jet.offset().scale(1.0D / length);
        Vec3 velocity = jet.velocity();
        double outwardSpeed = velocity.dot(normal);
        if (outwardSpeed > 0.0D) {
            velocity = velocity.subtract(normal.scale(outwardSpeed));
        }
        return new JetStep(normal.scale(maxLength), velocity);
    }

    private record JetStep(Vec3 offset, Vec3 velocity) {
    }

    private static Vec3[] behindBackOrbs(LivingEntity caster, int chargeTicks) {
        Vec3 look = horizontalLook(caster);
        Vec3 back = look.scale(-1.0D);
        Vec3 right = new Vec3(-look.z, 0.0D, look.x).normalize();
        double side = 0.64D + caster.getBbWidth() * 0.35D;
        double rear = 1.05D + caster.getBbWidth() * 0.25D;
        double lift = 0.18D + Math.sin(chargeTicks * 0.16D) * 0.04D;
        Vec3 center = caster.position().add(0.0D, caster.getBbHeight() * 0.62D, 0.0D);
        Vec3 left = center.add(back.scale(rear)).subtract(right.scale(side)).add(0.0D, lift, 0.0D);
        Vec3 rightOrb = center.add(back.scale(rear)).add(right.scale(side)).add(0.0D, lift, 0.0D);
        return new Vec3[] {left, rightOrb};
    }

    private static Vec3[] handAnchors(LivingEntity caster) {
        Vec3 look = safeLook(caster);
        double width = caster.getBbWidth();
        double reach = 0.6D + width;
        Vec3 horizontal = horizontalLook(caster);
        Vec3 right = new Vec3(-horizontal.z, 0.0D, horizontal.x);
        Vec3 midpoint = caster.position().add(0.0D, caster.getBbHeight() * 0.74D, 0.0D)
                .add(look.scale(reach));
        double sideOffset = 0.18D + width * 0.20D;
        return new Vec3[] {
                midpoint.subtract(right.scale(sideOffset)),
                midpoint.add(right.scale(sideOffset))
        };
    }

    private static Vec3 handMidpoint(LivingEntity caster) {
        Vec3[] hands = handAnchors(caster);
        return hands[0].add(hands[1]).scale(0.5D);
    }

    private static Vec3 horizontalLook(LivingEntity caster) {
        Vec3 look = safeLook(caster);
        Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
        if (horizontal.lengthSqr() > 1.0E-8D) {
            return horizontal.normalize();
        }
        double yaw = Math.toRadians(caster.getYRot());
        return new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw)).normalize();
    }

    private static Vec3 safeLook(LivingEntity caster) {
        Vec3 look = caster.getLookAngle();
        if (look.lengthSqr() > 1.0E-8D) {
            return look.normalize();
        }
        double yaw = Math.toRadians(caster.getYRot());
        return new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw)).normalize();
    }

    private static void applyRoot(LivingEntity caster) {
        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 9, false, false));
    }

    /** Reasserts the original Piercing Blood clasp every tick so shared-layer cancels cannot replace it. */
    private static void maintainClaspedHands(ServerLevel level, LivingEntity caster) {
        Attribute animation = (Attribute)JujutsucraftModAttributes.ANIMATION_1.get();
        if (caster.getAttributes().hasAttribute(animation)) {
            caster.getAttribute(animation).setBaseValue(-4.0D);
        }
        PlayAnimationProcedure.execute(level, caster);
    }

    private static Callbacks integratedCallbacks() {
        return new Callbacks() {
            @Override
            public boolean spendCe(LivingEntity caster, double amount) {
                return TenShadowsCosts.spend(caster, amount);
            }

            @Override
            public void startCooldown(LivingEntity caster, int cooldownTicks) {
                TenShadowsCosts.startCooldown(caster, TenShadowsMove.PIERCING_WATER, cooldownTicks);
            }
        };
    }
}
