package net.mcreator.jujutsucraft.addon.tenshadows.ability.movement;

import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side movement for normal Nue rides and the non-steerable fall-cover Nue. */
public final class NueRideController {
    private static final String KEY_RECOVERY = "jjkbrp_ts_nue_recovery";
    private static final String KEY_DIR_X = "jjkbrp_ts_nue_dir_x";
    private static final String KEY_DIR_Z = "jjkbrp_ts_nue_dir_z";
    private static final String KEY_CONTROLLED = "jjkbrp_ts_nue_controlled";
    private static final String KEY_PREVIOUS_NO_AI = "jjkbrp_ts_nue_previous_no_ai";
    private static final String KEY_PREVIOUS_NO_GRAVITY = "jjkbrp_ts_nue_previous_no_gravity";
    private static final double LEGACY_SUPPRESSION_SENTINEL = -999.0D;
    private static final double HANGING_SEAT_Y = -1.05D;
    private static final String RIDE_ANIMATION = "nue_ride";
    private static final String RECOVERY_RIDE_ANIMATION = "nue_recovery_ride";
    private static final String GIANT_RIDE_ANIMATION = "nue_giant_ride";
    private static final Map<UUID, ControlInput> CLIENT_INPUTS = new ConcurrentHashMap<>();

    private NueRideController() {
    }

    public record ControlInput(float forward, float strafe, boolean jump, boolean sprint) {
        public static final ControlInput IDLE = new ControlInput(0.0F, 0.0F, false, false);
    }

    public record Config(double flightMultiplier, double verticalSpeed, double recoveryHorizontalSpeed,
                         double recoveryDescentSpeed) {
        public static final Config DEFAULT = new Config(3.0D, 0.65D, 0.55D, 0.42D);

        public Config {
            flightMultiplier = Math.max(0.0D, flightMultiplier);
            verticalSpeed = Math.max(0.0D, verticalSpeed);
            recoveryHorizontalSpeed = Math.max(0.0D, recoveryHorizontalSpeed);
            recoveryDescentSpeed = Math.max(0.05D, recoveryDescentSpeed);
        }
    }

    public enum RecoveryStatus {
        ACTIVE,
        LANDED,
        CANCELLED,
        INVALID
    }

    /** Ready-to-wire player tick that consumes the synchronized jump/sprint/movement input. */
    public static boolean tickRider(ServerPlayer rider) {
        if (rider == null || !(rider.getVehicle() instanceof NueEntity nue)) {
            return false;
        }
        // Recovery Nue is controlled exclusively by FallRecoveryController. Treating its activation
        // crouch edge as a normal Nue dismount caused an immediate dismount/remount jitter.
        if (isRecoveryNue(nue)) {
            return false;
        }
        long now = rider.level().getGameTime();
        CompoundTag inputData = rider.getPersistentData();
        boolean fresh = now - inputData.getLong(TenShadowsData.KEY_INPUT_TICK) <= 5L;
        boolean freshCrouchEdge = inputData.contains(TenShadowsData.KEY_INPUT_CROUCH_EDGE_TICK)
                && now - inputData.getLong(TenShadowsData.KEY_INPUT_CROUCH_EDGE_TICK) <= 2L;
        if (freshCrouchEdge || fresh && inputData.getBoolean(TenShadowsData.KEY_INPUT_CROUCH)) {
            inputData.remove(TenShadowsData.KEY_INPUT_CROUCH_EDGE_TICK);
            return dismountNormalRide(nue, rider);
        }
        if (!TenShadowsRules.enabled(rider, TenShadowsRules.NUE_RIDE)) {
            stopControlledRide(nue);
            TenShadowsPlayerAnimations.clear(rider);
            return false;
        }
        startControlledRide(nue, rider);
        return true;
    }

    /** Stores local input for the Nue's own travel tick, keeping prediction aligned with server movement. */
    public static boolean tickClientRider(LivingEntity rider, ControlInput input) {
        if (rider == null || !rider.level().isClientSide || !(rider.getVehicle() instanceof NueEntity nue)
                || isRecoveryNue(nue)
                || !TenShadowsRules.enabled(rider, TenShadowsRules.NUE_RIDE)) {
            if (rider != null) {
                CLIENT_INPUTS.remove(rider.getUUID());
            }
            return false;
        }
        CLIENT_INPUTS.put(rider.getUUID(), input == null ? ControlInput.IDLE : input);
        return true;
    }

    /** Handles the dismount edge immediately when the input packet reaches the authoritative server. */
    public static boolean handleServerCrouchEdge(ServerPlayer rider) {
        if (rider == null || !(rider.getVehicle() instanceof NueEntity nue) || isRecoveryNue(nue)) {
            return false;
        }
        return dismountNormalRide(nue, rider);
    }

    /** Spawns a base Nue, mounts the falling owner, and latches a fixed diagonal direction. */
    public static NueEntity spawnRecoveryNue(ServerLevel level, LivingEntity owner, Config config) {
        if (level == null || owner == null || !owner.isAlive()) {
            return null;
        }
        Config cfg = config == null ? Config.DEFAULT : config;
        Entity raw = JujutsucraftModEntities.NUE.get().create(level, null, null, owner.blockPosition(),
                MobSpawnType.MOB_SUMMONED, false, false);
        if (!(raw instanceof NueEntity nue)) {
            return null;
        }

        Vec3 direction = horizontalLook(owner);
        nue.moveTo(owner.getX(), owner.getY() - 1.0D, owner.getZ(), owner.getYRot(), 0.0F);
        TenShadowsData.markOwned(nue, owner, 4);
        nue.getPersistentData().putBoolean(KEY_RECOVERY, true);
        if (nue instanceof NueRideState state) {
            state.jjkbrp$setRecoveryRide(true);
        }
        nue.getPersistentData().putDouble(KEY_DIR_X, direction.x);
        nue.getPersistentData().putDouble(KEY_DIR_Z, direction.z);
        suppressBaseMovement(nue);
        nue.setNoGravity(true);
        nue.setNoAi(true);
        float fixedYaw = yaw(direction);
        if (nue instanceof NueRideState state) {
            state.jjkbrp$setRecoveryYaw(fixedYaw);
        }
        nue.setYRot(fixedYaw);
        nue.setYHeadRot(fixedYaw);
        nue.setYBodyRot(fixedYaw);
        if (!level.addFreshEntity(nue) || !owner.startRiding(nue, true)) {
            nue.discard();
            return null;
        }
        owner.fallDistance = 0.0F;
        TenShadowsPlayerAnimations.playLoop(owner, RECOVERY_RIDE_ANIMATION);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                nue.getX(), nue.getY(0.45D), nue.getZ(), 18, 0.9D, 0.55D, 0.9D, 0.025D);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                nue.getX(), nue.getY(0.5D), nue.getZ(), 14, 1.0D, 0.45D, 1.0D, 0.08D);
        level.playSound(null, nue.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS,
                1.15F, 0.78F);
        return nue;
    }

    /** Starts the server-owned normal ride state without relying on the base Nue's AI travel branch. */
    public static boolean startControlledRide(NueEntity nue, LivingEntity rider) {
        if (nue == null || rider == null || !nue.isAlive() || rider.getVehicle() != nue
                || isRecoveryNue(nue) || !TenShadowsRules.enabled(rider, TenShadowsRules.NUE_RIDE)) {
            return false;
        }
        if (beginControlledRide(nue)) {
            TenShadowsPlayerAnimations.playLoop(rider, controlledRideAnimation(nue));
        }
        return true;
    }

    /** Runs once from NueEntity.travel, on both sides, so no later base-AI travel can erase the input. */
    public static boolean travelControlledRide(NueEntity nue) {
        if (nue == null || !nue.isAlive() || isRecoveryNue(nue) || nue.getPassengers().isEmpty()
                || !(nue.getPassengers().get(0) instanceof LivingEntity rider)
                || !TenShadowsRules.enabled(rider, TenShadowsRules.NUE_RIDE)) {
            return false;
        }

        ControlInput controls;
        if (nue.level().isClientSide) {
            controls = CLIENT_INPUTS.get(rider.getUUID());
            if (controls == null) {
                return false;
            }
            suppressBaseMovement(nue);
            nue.setNoAi(true);
            nue.setNoGravity(true);
            // The server owns vehicle movement. Moving the same Nue independently on the client
            // caused constant correction packets, visible as model and passenger jitter.
            nue.setDeltaMovement(Vec3.ZERO);
            return true;
        } else if (rider instanceof ServerPlayer serverPlayer) {
            startControlledRide(nue, rider);
            controls = serverInput(serverPlayer);
        } else {
            return false;
        }

        applyControlledMotion(nue, rider, controls, config(rider));
        return true;
    }

    /** Applies the requested x3 flight and jump-up/sprint-down controls to a normal ridden Nue. */
    public static boolean tickControlledRide(NueEntity nue, LivingEntity rider, ControlInput input, Config config) {
        if (nue == null || rider == null || !nue.isAlive() || rider.getVehicle() != nue
                || nue.getPersistentData().getBoolean(KEY_RECOVERY)) {
            return false;
        }
        Config cfg = config == null ? Config.DEFAULT : config;
        ControlInput controls = input == null ? ControlInput.IDLE : input;
        if (!nue.level().isClientSide && beginControlledRide(nue)) {
            TenShadowsPlayerAnimations.playLoop(rider, controlledRideAnimation(nue));
        }
        applyControlledMotion(nue, rider, controls, cfg);
        return true;
    }

    private static void applyControlledMotion(NueEntity nue, LivingEntity rider, ControlInput controls,
                                              Config config) {
        float yaw = rider.getYRot();
        nue.setYRot(yaw);
        nue.setYHeadRot(yaw);
        nue.setYBodyRot(yaw);
        double baseSpeed = nue.getAttribute(Attributes.MOVEMENT_SPEED) == null
                ? 0.3D : Math.max(0.3D, nue.getAttribute(Attributes.MOVEMENT_SPEED).getValue());
        NueFlightControl.Motion requested = NueFlightControl.calculate(yaw, controls.forward(),
                controls.strafe(), controls.jump(), controls.sprint(),
                baseSpeed * config.flightMultiplier(), config.verticalSpeed(), nue.getDeltaMovement().y);
        if (nue instanceof NueRideState state) {
            float targetPitch = controls.jump() && !controls.sprint() ? -0.5F
                    : controls.sprint() && !controls.jump() ? 0.44F : 0.0F;
            state.jjkbrp$setFlightHeadPitch(Mth.lerp(0.3F,
                    state.jjkbrp$getFlightHeadPitch(), targetPitch));
        }
        Vec3 motion = new Vec3(requested.x(), requested.y(), requested.z());
        nue.setDeltaMovement(motion);
        nue.move(MoverType.SELF, motion);
        nue.setDeltaMovement(motion);
        nue.hasImpulse = true;
        positionRiderAtHangingSeat(nue, rider);
        rider.fallDistance = 0.0F;
    }

    /** Advances a recovery Nue at a fixed diagonal angle; rider input is intentionally ignored. */
    public static RecoveryStatus tickRecovery(ServerLevel level, NueEntity nue, LivingEntity rider,
                                               boolean shiftHeld, Config config) {
        if (level == null || nue == null || rider == null || !nue.isAlive() || !rider.isAlive()
                || !nue.getPersistentData().getBoolean(KEY_RECOVERY)) {
            return RecoveryStatus.INVALID;
        }
        if (!shiftHeld) {
            dismountAndDiscard(nue, rider, false);
            return RecoveryStatus.CANCELLED;
        }
        Config cfg = config == null ? Config.DEFAULT : config;
        suppressBaseMovement(nue);
        if (rider.getVehicle() != nue) {
            rider.startRiding(nue, true);
        }

        Vec3 direction = new Vec3(nue.getPersistentData().getDouble(KEY_DIR_X), 0.0D,
                nue.getPersistentData().getDouble(KEY_DIR_Z));
        if (direction.lengthSqr() < 1.0E-6D) {
            direction = horizontalFromYaw(nue instanceof NueRideState state
                    ? state.jjkbrp$getRecoveryYaw() : nue.getYRot());
        } else {
            direction = direction.normalize();
        }
        Vec3 step = direction.scale(cfg.recoveryHorizontalSpeed())
                .add(0.0D, -cfg.recoveryDescentSpeed(), 0.0D);
        float fixedYaw = yaw(direction);
        if (nue instanceof NueRideState state) {
            state.jjkbrp$setRecoveryYaw(fixedYaw);
        }
        nue.setYRot(fixedYaw);
        nue.setYHeadRot(fixedYaw);
        nue.setYBodyRot(fixedYaw);
        rider.setYRot(fixedYaw);
        rider.setYBodyRot(fixedYaw);
        rider.setYHeadRot(fixedYaw);
        rider.setXRot(0.0F);
        if (!level.noCollision(nue, nue.getBoundingBox().move(step))) {
            Vec3 downOnly = new Vec3(0.0D, -cfg.recoveryDescentSpeed(), 0.0D);
            if (!level.noCollision(nue, nue.getBoundingBox().move(downOnly))) {
                rider.fallDistance = 0.0F;
                dismountAndDiscard(nue, rider, true);
                return RecoveryStatus.LANDED;
            }
            step = downOnly;
        }

        nue.teleportTo(nue.getX() + step.x, nue.getY() + step.y, nue.getZ() + step.z);
        nue.setDeltaMovement(Vec3.ZERO);
        positionRiderAtHangingSeat(nue, rider);
        rider.fallDistance = 0.0F;
        return RecoveryStatus.ACTIVE;
    }

    public static boolean isRecoveryNue(Entity entity) {
        return entity instanceof NueEntity nue && ((nue instanceof NueRideState state
                && state.jjkbrp$isRecoveryRide()) || entity.getPersistentData().getBoolean(KEY_RECOVERY));
    }

    public static boolean isControlledNue(Entity entity) {
        return entity instanceof NueEntity nue && ((nue instanceof NueRideState state
                && state.jjkbrp$isControlledRide()) || entity.getPersistentData().getBoolean(KEY_CONTROLLED));
    }

    /** Ends a fall-cover Nue through the same visible cleanup used by its landing path. */
    public static boolean finishRecoveryNue(NueEntity nue, LivingEntity rider, boolean landed) {
        if (nue == null || rider == null || !isRecoveryNue(nue) || !nue.isAlive()) {
            return false;
        }
        dismountAndDiscard(nue, rider, landed);
        return true;
    }

    /** Restores synced ride flags after a Nue is reconstructed from its persistent entity NBT. */
    public static void restorePersistedRideState(NueEntity nue) {
        if (nue instanceof NueRideState state) {
            state.jjkbrp$setRecoveryRide(nue.getPersistentData().getBoolean(KEY_RECOVERY));
            state.jjkbrp$setControlledRide(nue.getPersistentData().getBoolean(KEY_CONTROLLED));
            if (state.jjkbrp$isRecoveryRide()) {
                Vec3 direction = new Vec3(nue.getPersistentData().getDouble(KEY_DIR_X), 0.0D,
                        nue.getPersistentData().getDouble(KEY_DIR_Z));
                if (direction.lengthSqr() >= 1.0E-6D) {
                    state.jjkbrp$setRecoveryYaw(yaw(direction.normalize()));
                }
            }
        }
    }

    public static void stopControlledRide(NueEntity nue) {
        if (nue == null || !nue.getPersistentData().getBoolean(KEY_CONTROLLED)) {
            return;
        }
        nue.setNoAi(nue.getPersistentData().getBoolean(KEY_PREVIOUS_NO_AI));
        nue.setNoGravity(nue.getPersistentData().getBoolean(KEY_PREVIOUS_NO_GRAVITY));
        nue.setDeltaMovement(Vec3.ZERO);
        sanitizeLegacySuppression(nue);
        nue.getPersistentData().remove(KEY_CONTROLLED);
        if (nue instanceof NueRideState state) {
            state.jjkbrp$setControlledRide(false);
            state.jjkbrp$setFlightHeadPitch(0.0F);
        }
        nue.getPersistentData().remove(KEY_PREVIOUS_NO_AI);
        nue.getPersistentData().remove(KEY_PREVIOUS_NO_GRAVITY);
    }

    private static boolean beginControlledRide(NueEntity nue) {
        boolean newlyControlled = !nue.getPersistentData().getBoolean(KEY_CONTROLLED);
        if (!nue.getPersistentData().getBoolean(KEY_CONTROLLED)) {
            sanitizeLegacySuppression(nue);
            nue.getPersistentData().putBoolean(KEY_CONTROLLED, true);
            if (nue instanceof NueRideState state) {
                state.jjkbrp$setControlledRide(true);
            }
            nue.getPersistentData().putBoolean(KEY_PREVIOUS_NO_AI, nue.isNoAi());
            nue.getPersistentData().putBoolean(KEY_PREVIOUS_NO_GRAVITY, nue.isNoGravity());
        }
        suppressBaseMovement(nue);
        nue.setNoAi(true);
        nue.setNoGravity(true);
        return newlyControlled;
    }

    private static String controlledRideAnimation(NueEntity nue) {
        return nue != null && nue.getPersistentData().getBoolean("Giant")
                ? GIANT_RIDE_ANIMATION : RIDE_ANIMATION;
    }

    private static Config config(LivingEntity rider) {
        return new Config(
                TenShadowsRules.value(rider, TenShadowsRules.NUE_SPEED_PERCENT, 300) / 100.0D,
                TenShadowsRules.value(rider, TenShadowsRules.NUE_VERTICAL_TENTHS, 5) / 10.0D,
                0.55D, 0.42D);
    }

    private static ControlInput serverInput(ServerPlayer rider) {
        CompoundTag inputData = rider.getPersistentData();
        long now = rider.level().getGameTime();
        boolean fresh = now - inputData.getLong(TenShadowsData.KEY_INPUT_TICK) <= 5L;
        return fresh
                ? new ControlInput(inputData.getFloat(TenShadowsData.KEY_INPUT_FORWARD),
                        inputData.getFloat(TenShadowsData.KEY_INPUT_STRAFE),
                        inputData.getBoolean(TenShadowsData.KEY_INPUT_JUMP),
                        inputData.getBoolean(TenShadowsData.KEY_INPUT_SPRINT))
                : ControlInput.IDLE;
    }

    private static boolean dismountNormalRide(NueEntity nue, LivingEntity rider) {
        CLIENT_INPUTS.remove(rider.getUUID());
        stopControlledRide(nue);
        TenShadowsRideControl.dismountByController(rider);
        TenShadowsPlayerAnimations.clear(rider);
        rider.hurtMarked = true;
        return true;
    }

    private static void suppressBaseMovement(NueEntity nue) {
        nue.setTarget(null);
        nue.getNavigation().stop();
    }

    private static void dismountAndDiscard(NueEntity nue, LivingEntity rider, boolean landed) {
        Vec3 direction = new Vec3(nue.getPersistentData().getDouble(KEY_DIR_X), 0.0D,
                nue.getPersistentData().getDouble(KEY_DIR_Z));
        if (direction.lengthSqr() < 1.0E-6D) {
            direction = horizontalFromYaw(nue instanceof NueRideState state
                    ? state.jjkbrp$getRecoveryYaw() : nue.getYRot());
        } else {
            direction = direction.normalize();
        }
        TenShadowsRideControl.dismountByController(rider);
        if (landed && nue.level() instanceof ServerLevel level) {
            placeOnNearbyGround(level, nue, rider);
        }
        TenShadowsPlayerAnimations.clear(rider);
        rider.fallDistance = 0.0F;
        rider.setDeltaMovement(landed
                ? new Vec3(direction.x * 0.18D, 0.05D, direction.z * 0.18D)
                : new Vec3(direction.x * 0.32D, -0.15D, direction.z * 0.32D));
        rider.hasImpulse = true;
        rider.hurtMarked = true;
        if (nue.level() instanceof ServerLevel level) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                    nue.getX(), nue.getY(0.45D), nue.getZ(), 20, 1.0D, 0.6D, 1.0D, 0.03D);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                    nue.getX(), nue.getY(0.5D), nue.getZ(), 16, 1.15D, 0.5D, 1.15D, 0.09D);
            level.playSound(null, nue.blockPosition(), SoundEvents.GENERIC_EXTINGUISH_FIRE,
                    SoundSource.PLAYERS, 0.9F, 0.72F);
        }
        nue.discard();
    }

    public static Vec3 hangingSeatPosition(NueEntity nue) {
        Vec3 forward = horizontalFromYaw(nue.getYRot());
        return nue.position().subtract(forward.scale(0.08D)).add(0.0D, HANGING_SEAT_Y, 0.0D);
    }

    private static void positionRiderAtHangingSeat(NueEntity nue, LivingEntity rider) {
        Vec3 seat = hangingSeatPosition(nue);
        rider.setPos(seat.x, seat.y, seat.z);
    }

    private static void placeOnNearbyGround(ServerLevel level, NueEntity nue, LivingEntity rider) {
        BlockPos center = BlockPos.containing(nue.getX(), nue.getBoundingBox().minY + 0.5D, nue.getZ());
        for (int radius = 0; radius <= 3; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (radius > 0 && Math.abs(dx) != radius && Math.abs(dz) != radius) {
                        continue;
                    }
                    if (tryPlaceOnColumn(level, rider, center.offset(dx, 0, dz), 12)) {
                        return;
                    }
                }
            }
        }

        int x = Mth.floor(nue.getX());
        int z = Mth.floor(nue.getZ());
        double surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 0.02D;
        double dx = x + 0.5D - rider.getX();
        double dy = surfaceY - rider.getY();
        double dz = z + 0.5D - rider.getZ();
        if (level.noCollision(rider, rider.getBoundingBox().move(dx, dy, dz))) {
            rider.teleportTo(x + 0.5D, surfaceY, z + 0.5D);
            return;
        }
        rider.teleportTo(nue.getX(), Math.max(rider.getY(), nue.getBoundingBox().maxY + 0.1D), nue.getZ());
    }

    private static boolean tryPlaceOnColumn(ServerLevel level, LivingEntity rider, BlockPos start, int depth) {
        int minimumY = Math.max(level.getMinBuildHeight(), start.getY() - Math.max(1, depth));
        for (int y = start.getY(); y >= minimumY; y--) {
            BlockPos ground = new BlockPos(start.getX(), y, start.getZ());
            VoxelShape shape = level.getBlockState(ground).getCollisionShape(level, ground);
            if (shape.isEmpty()) {
                continue;
            }
            double safeX = ground.getX() + 0.5D;
            double safeY = ground.getY() + shape.max(Direction.Axis.Y) + 0.02D;
            double safeZ = ground.getZ() + 0.5D;
            double dx = safeX - rider.getX();
            double dy = safeY - rider.getY();
            double dz = safeZ - rider.getZ();
            if (level.noCollision(rider, rider.getBoundingBox().move(dx, dy, dz))) {
                rider.teleportTo(safeX, safeY, safeZ);
                return true;
            }
        }
        return false;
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

    private static float yaw(Vec3 direction) {
        return (float)(Math.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG);
    }

    private static Vec3 horizontalFromYaw(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vec3(-Math.sin(radians), 0.0D, Math.cos(radians));
    }

    /** Repairs Nue entities poisoned by the discarded controller that wrote permanent sentinel values. */
    private static void sanitizeLegacySuppression(NueEntity nue) {
        CompoundTag data = nue.getPersistentData();
        if (data.getDouble("cnt_follow") <= LEGACY_SUPPRESSION_SENTINEL) {
            data.putDouble("cnt_follow", 0.0D);
        }
        if (data.getDouble("cnt_x") <= LEGACY_SUPPRESSION_SENTINEL) {
            data.putDouble("cnt_x", 0.0D);
        }
        if (data.getDouble("skill") <= LEGACY_SUPPRESSION_SENTINEL) {
            data.putDouble("skill", 0.0D);
        }
    }
}
