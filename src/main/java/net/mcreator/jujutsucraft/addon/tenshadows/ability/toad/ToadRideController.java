package net.mcreator.jujutsucraft.addon.tenshadows.ability.toad;

import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsPlayerAnimations;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsRideControl;
import net.mcreator.jujutsucraft.addon.tenshadows.net.ToadHeadAttackPacket;
import net.mcreator.jujutsucraft.addon.tenshadows.net.ToadHopAnimationPacket;
import net.mcreator.jujutsucraft.addon.tenshadows.net.ToadJumpChargePacket;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/** Input movement, inside-belly seating, leap and swim support for a normal base Toad ride. */
public final class ToadRideController {
    private static final String KEY_PREVIOUS_JUMP = "jjkbrp_ts_toad_previous_jump";
    private static final String KEY_RIDE_ACTIVE = "jjkbrp_ts_toad_ride_active";
    private static final String KEY_PREVIOUS_NO_AI = "jjkbrp_ts_toad_previous_no_ai";
    private static final String KEY_PREVIOUS_NO_GRAVITY = "jjkbrp_ts_toad_previous_no_gravity";
    private static final String KEY_VERTICAL_SPEED = "jjkbrp_ts_toad_vertical_speed";
    private static final String KEY_JUMP_CHARGE_TICKS = "jjkbrp_ts_toad_jump_charge_ticks";
    private static final String KEY_JUMP_PENDING = "jjkbrp_ts_toad_jump_pending";
    private static final String KEY_JUMP_LATCHED = "jjkbrp_ts_toad_jump_latched";
    private static final String KEY_LAST_SYNCED_CHARGE = "jjkbrp_ts_toad_last_synced_charge";
    private static final String KEY_HOP_ANIMATION_UNTIL = "jjkbrp_ts_toad_hop_animation_until";
    private static final String KEY_HOP_AIRBORNE = "jjkbrp_ts_toad_hop_airborne";
    private static final String KEY_HOP_LEFT_GROUND = "jjkbrp_ts_toad_hop_left_ground";
    private static final String KEY_ATTACK_ANIMATION_UNTIL = "jjkbrp_ts_toad_attack_animation_until";
    static final int MAX_JUMP_CHARGE_TICKS = 40;
    static final double ORIGINAL_GROUNDED_HOP_VELOCITY = 0.6D;

    private ToadRideController() {
    }

    public record Input(float forward, float strafe, boolean jump, boolean crouch) {
        public static final Input IDLE = new Input(0.0F, 0.0F, false, false);
    }

    public record Config(double movementMultiplier, double swimMultiplier, double leapVelocity,
                         double highLeapVelocity, double highLeapForwardBoost, double swimVerticalSpeed,
                         double seatHeightFraction) {
        public static final Config DEFAULT = new Config(1.0D, 1.5D, 0.85D,
                2.85D, 1.8D, 0.32D, 0.08D);

        public Config {
            movementMultiplier = Math.max(0.0D, movementMultiplier);
            swimMultiplier = Math.max(0.0D, swimMultiplier);
            leapVelocity = Math.max(0.0D, leapVelocity);
            highLeapVelocity = Math.max(leapVelocity, highLeapVelocity);
            highLeapForwardBoost = Math.max(0.0D, highLeapForwardBoost);
            swimVerticalSpeed = Math.max(0.0D, swimVerticalSpeed);
            seatHeightFraction = Math.max(0.05D, Math.min(0.8D, seatHeightFraction));
        }
    }

    public static boolean tickRider(ServerPlayer rider) {
        if (rider == null || !(rider.getVehicle() instanceof ToadEntity toad)
                || !TenShadowsRules.enabled(rider, TenShadowsRules.TOAD_RIDE)) {
            return false;
        }
        long now = rider.level().getGameTime();
        CompoundTag data = rider.getPersistentData();
        boolean fresh = now - data.getLong(TenShadowsData.KEY_INPUT_TICK) <= 5L;
        Input input = fresh
                ? new Input(data.getFloat(TenShadowsData.KEY_INPUT_FORWARD),
                        data.getFloat(TenShadowsData.KEY_INPUT_STRAFE),
                        data.getBoolean(TenShadowsData.KEY_INPUT_JUMP),
                        data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH))
                : Input.IDLE;
        Config config = new Config(1.0D,
                TenShadowsRules.value(rider, TenShadowsRules.TOAD_SWIM_PERCENT, 150) / 100.0D,
                TenShadowsRules.value(rider, TenShadowsRules.TOAD_LEAP_HUNDREDTHS, 85) / 100.0D,
                Math.max(2.85D, TenShadowsRules.value(rider, TenShadowsRules.TOAD_LEAP_HUNDREDTHS, 85)
                        / 100.0D * 3.35D), 1.8D, 0.32D, 0.08D);
        return tick(toad, rider, input, config, fresh);
    }

    public static boolean tick(ToadEntity toad, LivingEntity rider, Input input, Config config) {
        return tick(toad, rider, input, config, true);
    }

    private static boolean tick(ToadEntity toad, LivingEntity rider, Input input, Config config,
                                boolean freshInput) {
        if (!isNormalOwnedToad(toad, rider) || rider.getVehicle() != toad) {
            return false;
        }
        Config cfg = config == null ? Config.DEFAULT : config;
        Input controls = input == null ? Input.IDLE : input;
        CompoundTag data = toad.getPersistentData();
        long now = toad.level().getGameTime();
        beginControlledRide(toad, rider);
        toad.setTarget(null);
        toad.getNavigation().stop();
        toad.removeEffect(MobEffects.LEVITATION);
        rider.removeEffect(MobEffects.LEVITATION);
        MobEffectInstance resistance = toad.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if (resistance == null || resistance.getAmplifier() < 1) {
            toad.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,
                    10, 1, false, false, false));
        }

        float rideYaw = rider.getYRot();
        toad.setYRot(rideYaw);
        toad.setYHeadRot(rideYaw);
        toad.setYBodyRot(rideYaw);
        Vec3 forward = horizontalLook(rider);
        Vec3 right = new Vec3(-forward.z, 0.0D, forward.x);
        Vec3 requested = forward.scale(controls.forward()).add(right.scale(controls.strafe()));
        if (requested.lengthSqr() > 1.0D) {
            requested = requested.normalize();
        }

        boolean inWater = toad.isInWaterOrBubble() || rider.isInWaterOrBubble();
        double baseSpeed = toad.getAttribute(Attributes.MOVEMENT_SPEED) == null
                ? 0.3D : toad.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue();
        double multiplier = cfg.movementMultiplier() * (inWater ? cfg.swimMultiplier() : 1.0D);
        Vec3 horizontal = requested.scale(baseSpeed * multiplier);
        double vertical = data.getDouble(KEY_VERTICAL_SPEED);
        boolean previousJump = data.getBoolean(KEY_PREVIOUS_JUMP);
        int jumpChargeTicks = data.getInt(KEY_JUMP_CHARGE_TICKS);
        boolean jumpPending = data.getBoolean(KEY_JUMP_PENDING);
        boolean jumpLatched = data.getBoolean(KEY_JUMP_LATCHED);
        boolean physicalTakeoff = false;
        boolean chargedTakeoff = false;

        if (inWater) {
            vertical = controls.jump() ? cfg.swimVerticalSpeed() : -0.025D;
            jumpChargeTicks = 0;
            jumpPending = false;
            jumpLatched = false;
            rider.setAirSupply(rider.getMaxAirSupply());
            toad.setAirSupply(toad.getMaxAirSupply());
        } else {
            boolean grounded = isGrounded(toad, vertical);
            if (freshInput) {
                if (jumpLatched) {
                    if (!controls.jump()) {
                        jumpLatched = false;
                    }
                } else if (!jumpPending) {
                    if (controls.jump()) {
                        jumpChargeTicks = Math.min(MAX_JUMP_CHARGE_TICKS, jumpChargeTicks + 1);
                        if (jumpChargeTicks >= MAX_JUMP_CHARGE_TICKS) {
                            jumpPending = true;
                        }
                    } else if (previousJump && jumpChargeTicks > 0) {
                        // Releasing during a normal movement hop queues the charged leap for landing.
                        jumpPending = true;
                    }
                }
                previousJump = controls.jump();
            }
            long hopUntil = data.getLong(KEY_HOP_ANIMATION_UNTIL);
            boolean movementClipReady = hopUntil == 0L
                    && !data.getBoolean(KEY_HOP_AIRBORNE);
            if (jumpPending && grounded && movementClipReady) {
                double charge = jumpChargeProgress(jumpChargeTicks);
                vertical = chargedLeapVelocity(cfg.leapVelocity(), cfg.highLeapVelocity(), charge);
                horizontal = forward.scale(baseSpeed * multiplier
                        + cfg.highLeapForwardBoost() * charge);
                jumpChargeTicks = 0;
                jumpPending = false;
                jumpLatched = freshInput ? controls.jump() : previousJump;
                physicalTakeoff = true;
                chargedTakeoff = true;
                toad.level().playSound(null, toad.blockPosition(), SoundEvents.FROG_STEP,
                        SoundSource.NEUTRAL, 1.0F, 0.68F + (float)charge * 0.25F);
            } else if (grounded && !jumpPending && movementClipReady
                    && (requested.lengthSqr() > 1.0E-4D
                    || jumpChargeTicks > 0 && !jumpLatched)) {
                // The original JJC AI makes a moving Toad hop on every landing instead of sliding.
                vertical = ORIGINAL_GROUNDED_HOP_VELOCITY;
                physicalTakeoff = true;
            } else if (!grounded) {
                // Charge is retained through the original Toad's movement hops.
                vertical = Math.max(-1.2D, (vertical - 0.08D) * 0.98D);
            } else {
                vertical = 0.0D;
            }
        }
        data.putBoolean(KEY_PREVIOUS_JUMP, previousJump);
        data.putInt(KEY_JUMP_CHARGE_TICKS, jumpChargeTicks);
        data.putBoolean(KEY_JUMP_PENDING, jumpPending);
        data.putBoolean(KEY_JUMP_LATCHED, jumpLatched);
        syncJumpCharge(rider, data, jumpChargeTicks);

        // Zero horizontal input means zero horizontal drive, including while airborne.
        if (Math.abs(controls.forward()) < 0.01F && Math.abs(controls.strafe()) < 0.01F
                && !(chargedTakeoff && vertical > 0.0D)) {
            horizontal = Vec3.ZERO;
        }
        Vec3 motion = new Vec3(horizontal.x, vertical, horizontal.z);
        toad.setDeltaMovement(motion);
        toad.move(MoverType.SELF, motion);
        if (toad.verticalCollision) {
            vertical = 0.0D;
        }
        data.putDouble(KEY_VERTICAL_SPEED, vertical);
        toad.setDeltaMovement(Vec3.ZERO);
        toad.hasImpulse = true;
        toad.fallDistance = 0.0F;
        rider.fallDistance = 0.0F;
        if (physicalTakeoff) {
            playOriginalHopAnimation(toad);
        }
        updateOriginalAnimationState(toad);
        positionRiderInside(toad, rider, cfg.seatHeightFraction());
        return true;
    }

    public static boolean tryMount(ToadEntity toad, LivingEntity rider) {
        if (!isNormalOwnedToad(toad, rider)) {
            return false;
        }
        if (rider.getVehicle() == toad) {
            return true;
        }
        if (rider.isPassenger() || !rider.startRiding(toad, true)) {
            return false;
        }
        beginControlledRide(toad, rider);
        return true;
    }

    public static void onDismount(ToadEntity toad, LivingEntity rider) {
        if (toad == null) {
            return;
        }
        CompoundTag data = toad.getPersistentData();
        if (!data.getBoolean(KEY_RIDE_ACTIVE)) {
            return;
        }
        toad.setNoAi(data.getBoolean(KEY_PREVIOUS_NO_AI));
        toad.setNoGravity(data.getBoolean(KEY_PREVIOUS_NO_GRAVITY));
        data.remove(KEY_RIDE_ACTIVE);
        data.remove(KEY_PREVIOUS_JUMP);
        data.remove(KEY_PREVIOUS_NO_AI);
        data.remove(KEY_PREVIOUS_NO_GRAVITY);
        data.remove(KEY_VERTICAL_SPEED);
        data.remove(KEY_JUMP_CHARGE_TICKS);
        data.remove(KEY_JUMP_PENDING);
        data.remove(KEY_JUMP_LATCHED);
        data.remove(KEY_HOP_ANIMATION_UNTIL);
        data.remove(KEY_HOP_AIRBORNE);
        data.remove(KEY_HOP_LEFT_GROUND);
        data.remove(KEY_ATTACK_ANIMATION_UNTIL);
        data.putInt(KEY_LAST_SYNCED_CHARGE, -1);
        syncJumpCharge(rider, data, 0);
        data.remove(KEY_LAST_SYNCED_CHARGE);
        toad.getEntityData().set(ToadEntity.SHOOT, false);
        toad.setAnimation("empty");
        toad.setDeltaMovement(Vec3.ZERO);
        ToadHopAnimationPacket.send(toad, false);
        TenShadowsPlayerAnimations.playRelease(rider, "toad_inside_release", 10);
    }

    /** Shift only dismounts; crouch-right-click remains the original return-summon interaction. */
    public static boolean handleServerCrouchEdge(ServerPlayer rider) {
        if (rider == null || !(rider.getVehicle() instanceof ToadEntity toad)
                || !isControlledRide(rider)) {
            return false;
        }
        onDismount(toad, rider);
        TenShadowsRideControl.dismountByController(rider);
        return true;
    }

    public static Vec3 seatPosition(ToadEntity toad, double seatHeightFraction) {
        double fraction = Math.max(0.05D, Math.min(0.8D, seatHeightFraction));
        return toad.position().add(0.0D, toad.getBbHeight() * fraction, 0.0D);
    }

    public static void positionRiderInside(ToadEntity toad, LivingEntity rider, double seatHeightFraction) {
        Vec3 seat = seatPosition(toad, seatHeightFraction);
        rider.setPos(seat.x, seat.y, seat.z);
    }

    public static boolean shouldSuppressShiftDismount(LivingEntity rider) {
        return false;
    }

    /** Uses the original Toad clips while preventing movement from replacing an active tongue pose. */
    public static void playTongueAnimation(ToadEntity toad, boolean barrage, int sequence) {
        if (toad == null) {
            return;
        }
        CompoundTag data = toad.getPersistentData();
        data.putLong(KEY_ATTACK_ANIMATION_UNTIL, toad.level().getGameTime() + (barrage ? 5L : 10L));
        toad.getEntityData().set(ToadEntity.SHOOT, true);
        // The original attacking controller only owns the jaw/tongue bones, leaving walk free to move the body.
        ToadHeadAttackPacket.send(toad, barrage, sequence);
    }

    public static boolean isControlledRide(LivingEntity rider) {
        return rider != null && rider.getVehicle() instanceof ToadEntity toad
                && isNormalOwnedToad(toad, rider)
                && toad.getPersistentData().getBoolean(KEY_RIDE_ACTIVE);
    }

    public static boolean isControlledToad(ToadEntity toad) {
        return toad != null && toad.getPersistentData().getBoolean(KEY_RIDE_ACTIVE);
    }

    /** Returns true when the hit was consumed by the ridden Toad. Intended for the hurt mixin. */
    public static boolean redirectDamage(LivingEntity rider, DamageSource source, float amount) {
        if (rider == null || !(rider.getVehicle() instanceof ToadEntity toad)
                || !toad.getPersistentData().getBoolean(KEY_RIDE_ACTIVE) || !toad.isAlive()) {
            return false;
        }
        // The Toad owns the hit even when its own i-frames or immunity reject the damage.
        toad.hurt(source, amount);
        return true;
    }

    public static LivingEntity redirectTarget(LivingEntity originalTarget) {
        if (originalTarget != null && originalTarget.getVehicle() instanceof ToadEntity toad
                && toad.getPersistentData().getBoolean(KEY_RIDE_ACTIVE) && toad.isAlive()) {
            return toad;
        }
        return originalTarget;
    }

    private static boolean isNormalOwnedToad(ToadEntity toad, LivingEntity rider) {
        if (toad == null || rider == null || !toad.isAlive()
                || toad.getPersistentData().getBoolean(TenShadowsData.KEY_VARIANT)) {
            return false;
        }
        String owner = toad.getPersistentData().getString("OWNER_UUID");
        return !owner.isEmpty() && owner.equals(rider.getUUID().toString());
    }

    private static void beginControlledRide(ToadEntity toad, LivingEntity rider) {
        CompoundTag data = toad.getPersistentData();
        if (!data.getBoolean(KEY_RIDE_ACTIVE)) {
            data.putBoolean(KEY_PREVIOUS_NO_AI, toad.isNoAi());
            data.putBoolean(KEY_PREVIOUS_NO_GRAVITY, toad.isNoGravity());
            data.putBoolean(KEY_RIDE_ACTIVE, true);
            data.putDouble(KEY_VERTICAL_SPEED, 0.0D);
            data.putInt(KEY_JUMP_CHARGE_TICKS, 0);
            data.putBoolean(KEY_JUMP_PENDING, false);
            data.putBoolean(KEY_JUMP_LATCHED, false);
            data.putBoolean(KEY_HOP_AIRBORNE, false);
            data.putBoolean(KEY_HOP_LEFT_GROUND, false);
            data.putInt(KEY_LAST_SYNCED_CHARGE, -1);
            syncJumpCharge(rider, data, 0);
            TenShadowsPlayerAnimations.playLoop(rider, "toad_inside");
        }
        toad.setNoAi(true);
        toad.setNoGravity(true);
    }

    private static void playOriginalHopAnimation(ToadEntity toad) {
        CompoundTag data = toad.getPersistentData();
        data.remove(KEY_HOP_ANIMATION_UNTIL);
        data.putBoolean(KEY_HOP_AIRBORNE, true);
        data.putBoolean(KEY_HOP_LEFT_GROUND, false);
        toad.setAnimation("walk");
        ToadHopAnimationPacket.send(toad, true);
    }

    private static void updateOriginalAnimationState(ToadEntity toad) {
        CompoundTag data = toad.getPersistentData();
        long now = toad.level().getGameTime();
        boolean grounded = isGrounded(toad, data.getDouble(KEY_VERTICAL_SPEED));
        long attackUntil = data.getLong(KEY_ATTACK_ANIMATION_UNTIL);
        if (attackUntil != 0L && attackUntil <= now) {
            data.remove(KEY_ATTACK_ANIMATION_UNTIL);
            toad.getEntityData().set(ToadEntity.SHOOT, false);
        }
        if (data.getBoolean(KEY_HOP_AIRBORNE)) {
            if (!grounded) {
                data.putBoolean(KEY_HOP_LEFT_GROUND, true);
            } else if (data.getBoolean(KEY_HOP_LEFT_GROUND)) {
                // Resume JJC's original walk clip only after a real takeoff and landing.
                data.putBoolean(KEY_HOP_AIRBORNE, false);
                data.remove(KEY_HOP_LEFT_GROUND);
                data.putLong(KEY_HOP_ANIMATION_UNTIL, now + 6L);
                ToadHopAnimationPacket.send(toad, false);
            }
        } else {
            long hopUntil = data.getLong(KEY_HOP_ANIMATION_UNTIL);
            if (hopUntil != 0L && hopUntil <= now) {
                data.remove(KEY_HOP_ANIMATION_UNTIL);
                toad.setAnimation("empty");
            }
        }
    }

    private static void syncJumpCharge(LivingEntity rider, CompoundTag toadData, int chargeTicks) {
        if (!(rider instanceof ServerPlayer serverPlayer)) {
            return;
        }
        int percent = jumpChargePercent(chargeTicks);
        if (toadData.getInt(KEY_LAST_SYNCED_CHARGE) == percent) {
            return;
        }
        toadData.putInt(KEY_LAST_SYNCED_CHARGE, percent);
        ModNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                new ToadJumpChargePacket(percent));
    }

    static double jumpChargeProgress(int chargeTicks) {
        return Math.max(0.0D, Math.min(1.0D,
                chargeTicks / (double)MAX_JUMP_CHARGE_TICKS));
    }

    static double chargedLeapVelocity(double minimum, double maximum, double progress) {
        double clamped = Math.max(0.0D, Math.min(1.0D, progress));
        return minimum + (Math.max(minimum, maximum) - minimum) * clamped;
    }

    static int jumpChargePercent(int chargeTicks) {
        return (int)Math.round(jumpChargeProgress(chargeTicks) * 100.0D);
    }

    private static Vec3 horizontalLook(LivingEntity entity) {
        Vec3 look = entity.getLookAngle();
        Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
        if (horizontal.lengthSqr() < 1.0E-6D) {
            double yaw = Math.toRadians(entity.getYRot());
            horizontal = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        return horizontal.normalize();
    }

    private static boolean isGrounded(ToadEntity toad, double verticalSpeed) {
        return toad.onGround() || toad.verticalCollision && verticalSpeed <= 0.0D
                || !toad.level().noCollision(toad, toad.getBoundingBox().move(0.0D, -0.12D, 0.0D));
    }
}
