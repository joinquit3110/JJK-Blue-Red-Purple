package net.mcreator.jujutsucraft.addon.tenshadows.ability.movement;

import java.util.UUID;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsBlockPolicy;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsDamage;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsSounds;
import net.mcreator.jujutsucraft.entity.MaxElephantEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** Lifecycle for base Max Elephant instances used by catch and sky-stomp variants. */
public final class ElephantController {
    private static final String KEY_MODE = "jjkbrp_ts_elephant_mode";
    private static final String KEY_OWNER = "jjkbrp_ts_elephant_owner";
    private static final String KEY_AGE = "jjkbrp_ts_elephant_age";
    private static final String KEY_LANDED = "jjkbrp_ts_elephant_landed";
    private static final String KEY_LANDED_AGE = "jjkbrp_ts_elephant_landed_age";
    private static final String KEY_DAMAGE = "jjkbrp_ts_elephant_damage";
    private static final String KEY_RADIUS = "jjkbrp_ts_elephant_radius";
    private static final String KEY_STAND_TICKS = "jjkbrp_ts_elephant_stand_ticks";
    private static final String KEY_FALL_SPEED = "jjkbrp_ts_elephant_fall_speed";
    private static final String KEY_IMPACT_X = "jjkbrp_ts_elephant_impact_x";
    private static final String KEY_IMPACT_Y = "jjkbrp_ts_elephant_impact_y";
    private static final String KEY_IMPACT_Z = "jjkbrp_ts_elephant_impact_z";
    private static final String KEY_AFTERSHOCK_STEP = "jjkbrp_ts_elephant_aftershock_step";
    private static final String KEY_AFTERSHOCK_STEPS = "jjkbrp_ts_elephant_aftershock_steps";
    private static final String KEY_START_Y = "jjkbrp_ts_elephant_start_y";
    private static final String KEY_DAMAGE_MULTIPLIER = "jjkbrp_ts_elephant_damage_multiplier";
    private static final String KEY_IMPACT_RADIUS = "jjkbrp_ts_elephant_impact_radius";
    private static final int MODE_CATCH = 1;
    private static final int MODE_SKY_STOMP = 2;
    private static final double SKY_STOMP_MAX_RANGE = 18.0D;
    private static final double MAX_SCALED_IMPACT_RADIUS = 18.0D;

    private ElephantController() {
    }

    public record Config(double catchDamage, double catchRadius, double skyDamage, double skyRadius,
                         double fallSpeed, double skySpawnHeight, int catchStandTicks, int skyStandTicks,
                         double knockUp) {
        public static final Config DEFAULT = new Config(24.0D, 4.0D, 30.0D, 5.0D,
                2.15D, 32.0D, 30, 20, 0.85D);

        public Config {
            catchDamage = Math.max(0.0D, catchDamage);
            catchRadius = Math.max(0.0D, catchRadius);
            skyDamage = Math.max(0.0D, skyDamage);
            skyRadius = Math.max(0.0D, skyRadius);
            fallSpeed = Math.max(0.05D, fallSpeed);
            skySpawnHeight = Math.max(4.0D, skySpawnHeight);
            catchStandTicks = Math.max(1, catchStandTicks);
            skyStandTicks = Math.max(1, skyStandTicks);
            knockUp = Math.max(0.0D, knockUp);
        }
    }

    public interface Hooks {
        Hooks DEFAULT = new Hooks() {
        };

        default boolean canHit(LivingEntity owner, LivingEntity target) {
            return TenShadowsData.canDamage(owner, target);
        }

        default boolean damage(ServerLevel level, MaxElephantEntity elephant, LivingEntity owner,
                               LivingEntity target, float amount) {
            return TenShadowsDamage.applyFinalCurseHit(level, elephant, target, amount, 0.28D, true);
        }

        default void onImpact(LivingEntity owner, MaxElephantEntity elephant, boolean catchMode) {
        }

        default void onEnd(LivingEntity owner, MaxElephantEntity elephant, boolean catchMode) {
        }
    }

    public enum TickStatus {
        ACTIVE,
        LANDED,
        ENDED,
        INVALID
    }

    public static MaxElephantEntity spawnCatch(ServerLevel level, LivingEntity owner, Config config) {
        if (level == null || owner == null || !owner.isAlive()) {
            return null;
        }
        Config cfg = config == null ? Config.DEFAULT : config;
        MaxElephantEntity elephant = create(level, owner.position().add(0.0D, -2.0D, 0.0D), owner,
                MODE_CATCH, cfg.catchDamage(), cfg.catchRadius(), cfg.catchStandTicks(), cfg.fallSpeed());
        if (elephant != null) {
            if (!owner.startRiding(elephant, true)) {
                dismiss(level, elephant, true);
                elephant.discard();
                return null;
            }
            owner.fallDistance = 0.0F;
            TenShadowsPlayerAnimations.playLoop(owner, "elephant_catch_ride");
        }
        return elephant;
    }

    public static MaxElephantEntity spawnSkyStomp(ServerLevel level, LivingEntity owner, Vec3 impactPoint,
                                                   Config config) {
        if (level == null || owner == null || !owner.isAlive()) {
            return null;
        }
        Config cfg = config == null ? Config.DEFAULT : config;
        Vec3 target = impactPoint == null ? owner.position().add(owner.getLookAngle().scale(24.0D)) : impactPoint;
        double maxY = level.getMaxBuildHeight() - 8.0D;
        Vec3 spawn = new Vec3(target.x, Math.min(maxY, target.y + cfg.skySpawnHeight()), target.z);
        return create(level, spawn, owner, MODE_SKY_STOMP, cfg.skyDamage(), cfg.skyRadius(),
                cfg.skyStandTicks(), cfg.fallSpeed());
    }

    /** Core activation entry point: locked target wins, then the supplied look/maximum-range aim point. */
    public static MaxElephantEntity spawnStomp(ServerLevel level, LivingEntity owner, LivingEntity target,
                                               Vec3 aimPoint, double height, double damage, double radius) {
        Vec3 impact = resolveSkyImpact(level, owner, target, aimPoint);
        Config config = new Config(24.0D, 4.0D, damage, radius, 2.15D, height, 30, 20, 0.85D);
        return spawnSkyStomp(level, owner, impact, config);
    }

    private static Vec3 resolveSkyImpact(ServerLevel level, LivingEntity owner, LivingEntity target, Vec3 aimPoint) {
        Vec3 desired = target == null ? aimPoint : target.position();
        if (desired == null) {
            desired = owner.position().add(TenShadowsData.horizontalLook(owner).scale(SKY_STOMP_MAX_RANGE));
        }
        Vec3 horizontal = new Vec3(desired.x - owner.getX(), 0.0D, desired.z - owner.getZ());
        if (horizontal.lengthSqr() > SKY_STOMP_MAX_RANGE * SKY_STOMP_MAX_RANGE) {
            horizontal = horizontal.normalize().scale(SKY_STOMP_MAX_RANGE);
        }
        double x = owner.getX() + horizontal.x;
        double z = owner.getZ() + horizontal.z;
        int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
        return new Vec3(x, groundY, z);
    }

    /** Ready-to-wire base entity tick; tunables needed at impact are persisted on spawn. */
    public static TickStatus tickTagged(MaxElephantEntity elephant) {
        if (elephant == null || !(elephant.level() instanceof ServerLevel level)) {
            return TickStatus.INVALID;
        }
        LivingEntity owner = resolveOwner(level, elephant);
        Config config = owner == null ? Config.DEFAULT : new Config(
                TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_CATCH_DAMAGE, 24),
                TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_CATCH_RADIUS, 4),
                TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_DAMAGE, 30),
                TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_RADIUS, 5),
                2.15D, TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_HEIGHT, 32),
                TenShadowsRules.value(owner, TenShadowsRules.ELEPHANT_CATCH_STAND, 30), 20, 0.85D);
        return tick(level, elephant, config, Hooks.DEFAULT);
    }

    /** Ticks a variant elephant; call from the server entity-tick hook after the base entity tick. */
    public static TickStatus tick(ServerLevel level, MaxElephantEntity elephant, Config config, Hooks hooks) {
        if (level == null || elephant == null || !elephant.isAlive() || !isVariant(elephant)) {
            return TickStatus.INVALID;
        }
        LivingEntity owner = resolveOwner(level, elephant);
        if (owner == null || !owner.isAlive()) {
            if (owner != null && owner.getVehicle() == elephant) {
                TenShadowsRideControl.dismountByController(owner);
            }
            dismiss(level, elephant, dataModeCatch(elephant));
            elephant.discard();
            return TickStatus.ENDED;
        }
        Config cfg = config == null ? Config.DEFAULT : config;
        Hooks callbacks = hooks == null ? Hooks.DEFAULT : hooks;
        CompoundTag data = elephant.getPersistentData();
        boolean catchMode = data.getInt(KEY_MODE) == MODE_CATCH;
        suppressBaseAi(elephant);
        data.putInt(KEY_AGE, data.getInt(KEY_AGE) + 1);
        syncVisualState(elephant);

        if (catchMode && !data.getBoolean(KEY_LANDED)) {
            if (owner.getVehicle() != elephant) {
                owner.startRiding(elephant, true);
            }
            owner.fallDistance = 0.0F;
        }

        if (!data.getBoolean(KEY_LANDED)) {
            double fallSpeed = data.contains(KEY_FALL_SPEED) ? data.getDouble(KEY_FALL_SPEED) : cfg.fallSpeed();
            emitDropTrail(level, elephant, catchMode, data.getInt(KEY_AGE));
            boolean landed = descendUntilBlocked(level, elephant, Math.max(0.05D, fallSpeed));
            updateFallDamageMultiplier(elephant, cfg);
            if (!landed) {
                return TickStatus.ACTIVE;
            }
            data.putBoolean(KEY_LANDED, true);
            data.putInt(KEY_LANDED_AGE, 0);
            syncVisualState(elephant);
            owner.fallDistance = 0.0F;
            double multiplier = Math.max(1.0D, data.getDouble(KEY_DAMAGE_MULTIPLIER));
            double impactRadius = scaledImpactRadius(data.getDouble(KEY_RADIUS), multiplier);
            data.putDouble(KEY_IMPACT_RADIUS, impactRadius);
            impact(level, elephant, owner, data.getDouble(KEY_DAMAGE) * multiplier, impactRadius,
                    cfg.knockUp(), callbacks, catchMode);
            return TickStatus.LANDED;
        }

        int landedAge = data.getInt(KEY_LANDED_AGE) + 1;
        data.putInt(KEY_LANDED_AGE, landedAge);
        syncVisualState(elephant);
        tickAftershock(level, elephant, catchMode, landedAge);
        int standTicks = Math.max(1, data.getInt(KEY_STAND_TICKS));
        if (landedAge < standTicks) {
            owner.fallDistance = 0.0F;
            return TickStatus.LANDED;
        }

        if (owner.getVehicle() == elephant) {
            TenShadowsRideControl.dismountByController(owner);
        }
        if (catchMode) {
            TenShadowsPlayerAnimations.clear(owner);
        }
        callbacks.onEnd(owner, elephant, catchMode);
        dismiss(level, elephant, catchMode);
        elephant.discard();
        return TickStatus.ENDED;
    }

    public static boolean isVariant(Entity entity) {
        return entity instanceof MaxElephantEntity && entity.getPersistentData().getInt(KEY_MODE) != 0;
    }

    public static boolean isCatch(Entity entity) {
        return entity instanceof MaxElephantEntity
                && entity.getPersistentData().getInt(KEY_MODE) == MODE_CATCH;
    }

    private static boolean dataModeCatch(MaxElephantEntity elephant) {
        return elephant.getPersistentData().getInt(KEY_MODE) == MODE_CATCH;
    }

    /** Used by fall-damage hooks while the owner is being carried by its catch elephant. */
    public static boolean protectsFall(LivingEntity rider) {
        if (rider == null || !(rider.getVehicle() instanceof MaxElephantEntity elephant)
                || !isCatch(elephant)) {
            return false;
        }
        CompoundTag data = elephant.getPersistentData();
        UUID ownerId = data.hasUUID(KEY_OWNER) ? data.getUUID(KEY_OWNER) : TenShadowsData.uuid(data, "OWNER_UUID");
        return ownerId != null && ownerId.equals(rider.getUUID());
    }

    private static MaxElephantEntity create(ServerLevel level, Vec3 position, LivingEntity owner, int mode,
                                             double damage, double radius, int standTicks, double fallSpeed) {
        Entity raw = JujutsucraftModEntities.MAX_ELEPHANT.get().create(level, null, null,
                BlockPos.containing(position), MobSpawnType.MOB_SUMMONED, false, false);
        if (!(raw instanceof MaxElephantEntity elephant)) {
            return null;
        }
        elephant.moveTo(position.x, position.y, position.z, owner.getYRot(), 0.0F);
        TenShadowsData.markOwned(elephant, owner, 7);
        CompoundTag data = elephant.getPersistentData();
        data.putInt(KEY_MODE, mode);
        data.putUUID(KEY_OWNER, owner.getUUID());
        data.putDouble(KEY_DAMAGE, damage);
        data.putDouble(KEY_RADIUS, radius);
        data.putInt(KEY_STAND_TICKS, Math.max(1, standTicks));
        data.putDouble(KEY_FALL_SPEED, Math.max(0.05D, fallSpeed));
        data.putDouble(KEY_START_Y, position.y);
        data.putDouble(KEY_DAMAGE_MULTIPLIER, 1.0D);
        data.putBoolean(KEY_LANDED, false);
        data.putBoolean("flag_fall", false);
        suppressBaseAi(elephant);
        elephant.setNoGravity(true);
        elephant.setNoAi(true);
        syncVisualState(elephant);
        if (!level.addFreshEntity(elephant)) {
            elephant.discard();
            return null;
        }
        level.sendParticles(ParticleTypes.POOF, position.x, position.y + 1.5D, position.z,
                42, 1.8D, 1.4D, 1.8D, 0.075D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, position.x, position.y + 1.2D, position.z,
                28, 1.55D, 1.0D, 1.55D, 0.045D);
        level.playSound(null, elephant.blockPosition(), TenShadowsSounds.SHADOW_LAUNCH.get(),
                SoundSource.HOSTILE, 1.25F, mode == MODE_SKY_STOMP ? 0.52F : 0.68F);
        level.playSound(null, elephant.blockPosition(), SoundEvents.RAVAGER_ROAR,
                SoundSource.HOSTILE, 0.75F, 0.62F);
        return elephant;
    }

    private static void suppressBaseAi(MaxElephantEntity elephant) {
        elephant.setTarget(null);
        elephant.getNavigation().stop();
        elephant.setDeltaMovement(Vec3.ZERO);
        CompoundTag data = elephant.getPersistentData();
        data.putDouble("cnt_follow", -1_000_000.0D);
        data.putDouble("cnt_x", -1_000_000.0D);
        data.putDouble("skill", -1_000.0D);
        data.putBoolean("flag_fall", false);
        data.putBoolean("flag_despawn", false);
    }

    /** Descends in collision-safe substeps so the impact happens on the surface, not above it. */
    private static boolean descendUntilBlocked(ServerLevel level, MaxElephantEntity elephant, double distance) {
        double remaining = Math.max(0.0D, distance);
        while (remaining > 1.0E-6D) {
            double step = Math.min(0.25D, remaining);
            if (!level.noCollision(elephant, elephant.getBoundingBox().move(0.0D, -step, 0.0D))) {
                elephant.setDeltaMovement(Vec3.ZERO);
                return true;
            }
            elephant.teleportTo(elephant.getX(), elephant.getY() - step, elephant.getZ());
            remaining -= step;
        }
        elephant.setDeltaMovement(Vec3.ZERO);
        return false;
    }

    private static void syncVisualState(MaxElephantEntity elephant) {
        if (elephant instanceof ElephantVisualState visual) {
            CompoundTag data = elephant.getPersistentData();
            LivingEntity owner = elephant.level() instanceof ServerLevel level ? resolveOwner(level, elephant) : null;
            visual.jjkbrp$setVisualState(data.getInt(KEY_MODE), data.getBoolean(KEY_LANDED),
                    data.getInt(KEY_LANDED_AGE), owner == null ? -1 : owner.getId(),
                    (float)Math.max(1.0D, data.getDouble(KEY_DAMAGE_MULTIPLIER)));
        }
    }

    private static void updateFallDamageMultiplier(MaxElephantEntity elephant, Config config) {
        CompoundTag data = elephant.getPersistentData();
        double startY = data.contains(KEY_START_Y) ? data.getDouble(KEY_START_Y) : elephant.getY();
        double fallenBlocks = Math.max(0.0D, startY - elephant.getY());
        // A full default 32-block drop doubles the impact. Early collisions visibly reduce the reward.
        double referenceDrop = Math.max(8.0D, config.skySpawnHeight());
        data.putDouble(KEY_DAMAGE_MULTIPLIER, fallDamageMultiplier(fallenBlocks, referenceDrop));
        syncVisualState(elephant);
    }

    /** Unbounded height reward; one configured full-height drop reaches 200% impact damage. */
    public static float fallDamageMultiplier(double fallenBlocks, double referenceDrop) {
        double safeFall = Double.isFinite(fallenBlocks) ? Math.max(0.0D, fallenBlocks) : 0.0D;
        double safeReference = Double.isFinite(referenceDrop) ? Math.max(8.0D, referenceDrop) : 32.0D;
        return (float)Math.min(Float.MAX_VALUE, 1.0D + safeFall / safeReference);
    }

    /** Radius follows the unbounded fall multiplier until the terrain-safety ceiling is reached. */
    public static double scaledImpactRadius(double baseRadius, double damageMultiplier) {
        double safeBase = Double.isFinite(baseRadius) ? Math.max(0.0D, baseRadius) : 0.0D;
        double safeMultiplier = Double.isFinite(damageMultiplier) ? Math.max(1.0D, damageMultiplier) : 1.0D;
        return Math.min(MAX_SCALED_IMPACT_RADIUS, safeBase * safeMultiplier);
    }

    private static LivingEntity resolveOwner(ServerLevel level, MaxElephantEntity elephant) {
        CompoundTag data = elephant.getPersistentData();
        UUID ownerId = data.hasUUID(KEY_OWNER) ? data.getUUID(KEY_OWNER) : TenShadowsData.uuid(data, "OWNER_UUID");
        Entity owner = ownerId == null ? null : level.getEntity(ownerId);
        return owner instanceof LivingEntity living ? living : null;
    }

    private static void impact(ServerLevel level, MaxElephantEntity elephant, LivingEntity owner,
                               double damage, double radius, double knockUp, Hooks hooks, boolean catchMode) {
        AABB area = elephant.getBoundingBox().inflate(Math.max(0.0D, radius), 1.5D, Math.max(0.0D, radius));
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                living -> living.isAlive() && hooks.canHit(owner, living))) {
            if (hooks.damage(level, elephant, owner, target, (float) Math.max(0.0D, damage))) {
                Vec3 away = target.position().subtract(elephant.position());
                Vec3 horizontal = new Vec3(away.x, 0.0D, away.z);
                if (horizontal.lengthSqr() > 1.0E-6D) {
                    horizontal = horizontal.normalize().scale(0.55D);
                }
                target.setDeltaMovement(target.getDeltaMovement().add(horizontal.x, knockUp, horizontal.z));
                target.hasImpulse = true;
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION, elephant.getX(), elephant.getY() + 0.2D, elephant.getZ(),
                Math.max(6, (int) radius), radius * 0.42D, 0.18D, radius * 0.42D, 0.0D);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, elephant.getX(), elephant.getY() + 0.15D,
                elephant.getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(ParticleTypes.POOF, elephant.getX(), elephant.getY() + 0.2D, elephant.getZ(),
                Math.max(32, (int) (radius * 14.0D)), radius * 0.65D, 0.25D, radius * 0.65D, 0.11D);
        Vec3 impactCenter = elephant.position();
        beginAftershock(elephant, impactCenter, radius);
        emitShockwaveRing(level, impactCenter, Math.max(1.4D, radius * 0.42D), true);
        shatterImpactBlocks(level, elephant, radius, catchMode);
        play(level, elephant.position(), new ResourceLocation("jujutsucraft", "stone_crash"), 1.8F, 0.52F);
        play(level, elephant.position(), new ResourceLocation("jujutsucraft", "crush"), 1.45F, 0.58F);
        level.playSound(null, elephant.blockPosition(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 1.35F, 0.62F);
        if (catchMode) {
            TenShadowsPlayerAnimations.play(owner, "elephant_catch_land");
        }
        hooks.onImpact(owner, elephant, catchMode);
    }

    private static void emitDropTrail(ServerLevel level, MaxElephantEntity elephant, boolean catchMode, int age) {
        double spread = catchMode ? 1.15D : 1.7D;
        level.sendParticles(ParticleTypes.CLOUD, elephant.getX(), elephant.getY() + 0.25D, elephant.getZ(),
                catchMode ? 7 : 12, spread, 0.2D, spread, 0.035D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, elephant.getX(), elephant.getY() + 2.2D, elephant.getZ(),
                catchMode ? 3 : 6, spread * 0.65D, 0.75D, spread * 0.65D, 0.022D);
        if (age % 8 == 0) {
            play(level, elephant.position(), new ResourceLocation("jujutsucraft", "gravity"),
                    catchMode ? 0.45F : 0.72F, catchMode ? 1.0F : 0.7F);
        }
    }

    private static void beginAftershock(MaxElephantEntity elephant, Vec3 center, double radius) {
        CompoundTag data = elephant.getPersistentData();
        data.putDouble(KEY_IMPACT_X, center.x);
        data.putDouble(KEY_IMPACT_Y, center.y);
        data.putDouble(KEY_IMPACT_Z, center.z);
        data.putInt(KEY_AFTERSHOCK_STEP, 0);
        data.putInt(KEY_AFTERSHOCK_STEPS, Math.max(4, Mth.ceil(Math.max(2.0D, radius) * 0.9D)));
    }

    private static void tickAftershock(ServerLevel level, MaxElephantEntity elephant,
                                       boolean catchMode, int landedAge) {
        CompoundTag data = elephant.getPersistentData();
        int steps = data.getInt(KEY_AFTERSHOCK_STEPS);
        int step = data.getInt(KEY_AFTERSHOCK_STEP);
        if (steps <= 0 || step >= steps || (landedAge & 1) != 0) {
            return;
        }
        step++;
        data.putInt(KEY_AFTERSHOCK_STEP, step);
        Vec3 center = new Vec3(data.getDouble(KEY_IMPACT_X), data.getDouble(KEY_IMPACT_Y),
                data.getDouble(KEY_IMPACT_Z));
        double storedRadius = data.contains(KEY_IMPACT_RADIUS)
                ? data.getDouble(KEY_IMPACT_RADIUS) : data.getDouble(KEY_RADIUS);
        double baseRadius = Math.max(2.0D, storedRadius);
        double ringRadius = baseRadius * (0.42D + 1.18D * step / steps);
        emitShockwaveRing(level, center, ringRadius, step == steps);
        fractureAftershockRing(level, elephant, center, ringRadius, catchMode);
        if (step == 1 || step == steps || (step & 1) == 0) {
            play(level, center, new ResourceLocation("jujutsucraft", "stone_crash"),
                    catchMode ? 0.75F : 1.05F, 0.72F - step * 0.035F);
        }
    }

    private static void emitShockwaveRing(ServerLevel level, Vec3 center, double radius, boolean explosive) {
        int points = Math.max(20, (int) Math.ceil(radius * 12.0D));
        for (int point = 0; point < points; point++) {
            double angle = Math.PI * 2.0D * point / points;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            level.sendParticles(explosive && point % 5 == 0 ? ParticleTypes.EXPLOSION : ParticleTypes.CLOUD,
                    x, center.y + 0.16D, z, 1, 0.08D, 0.04D, 0.08D, 0.035D);
        }
        BlockPos ground = BlockPos.containing(center).below();
        BlockState state = level.getBlockState(ground);
        if (state.isAir()) {
            state = Blocks.DIRT.defaultBlockState();
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                center.x, center.y + 0.28D, center.z, Math.max(20, (int) (radius * 7.0D)),
                radius * 0.72D, 0.28D, radius * 0.72D, 0.16D);
    }

    private static void fractureAftershockRing(ServerLevel level, MaxElephantEntity elephant, Vec3 center,
                                               double radius, boolean catchMode) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return;
        }
        int points = Math.max(18, Mth.ceil(radius * 8.0D));
        float maxHardness = catchMode ? 4.0F : 9.0F;
        for (int point = 0; point < points; point++) {
            if ((point + Mth.floor(radius * 10.0D)) % 3 == 0) {
                continue;
            }
            double angle = Math.PI * 2.0D * point / points;
            int x = Mth.floor(center.x + Math.cos(angle) * radius);
            int z = Mth.floor(center.z + Math.sin(angle) * radius);
            int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            BlockPos pos = new BlockPos(x, topY, z);
            BlockState state = level.getBlockState(pos);
            float hardness = state.getDestroySpeed(level, pos);
            if (state.isAir() || hardness < 0.0F || hardness > maxHardness
                    || !TenShadowsBlockPolicy.breakBlock(level, pos, elephant, maxHardness)) {
                continue;
            }
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    x + 0.5D, topY + 0.8D, z + 0.5D, 7, 0.3D, 0.25D, 0.3D, 0.14D);
            if (!catchMode && point % 5 == 0) {
                BlockPos below = pos.below();
                BlockState belowState = level.getBlockState(below);
                float belowHardness = belowState.getDestroySpeed(level, below);
                if (!belowState.isAir() && belowHardness >= 0.0F && belowHardness <= maxHardness * 0.75F) {
                    TenShadowsBlockPolicy.breakBlock(level, below, elephant, maxHardness * 0.75F);
                }
            }
        }
    }

    private static void shatterImpactBlocks(ServerLevel level, MaxElephantEntity elephant,
                                            double radius, boolean catchMode) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return;
        }
        int horizontal = Math.max(1, Mth.ceil(radius));
        int budget = Math.min(4096,
                Math.max(64, (int) Math.ceil(radius * radius * (catchMode ? 9.0D : 15.0D))));
        float maxHardness = catchMode ? 8.0F : 18.0F;
        int broken = 0;
        BlockPos center = elephant.blockPosition();
        for (int ring = 0; ring <= horizontal && broken < budget; ring++) {
            for (int y = 1; y >= -3 && broken < budget; y--) {
                for (int dx = -ring; dx <= ring && broken < budget; dx++) {
                    for (int dz = -ring; dz <= ring && broken < budget; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != ring
                                || dx * dx + dz * dz > radius * radius) {
                            continue;
                        }
                        BlockPos pos = center.offset(dx, y, dz);
                        BlockState state = level.getBlockState(pos);
                        float hardness = state.getDestroySpeed(level, pos);
                        if (state.isAir() || hardness < 0.0F || hardness > maxHardness) {
                            continue;
                        }
                        if (TenShadowsBlockPolicy.breakBlock(level, pos, elephant, maxHardness)) {
                            broken++;
                        }
                    }
                }
            }
        }
    }

    private static void dismiss(ServerLevel level, MaxElephantEntity elephant, boolean catchMode) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, elephant.getX(), elephant.getY() + 1.45D,
                elephant.getZ(), catchMode ? 30 : 46, 1.6D, 1.25D, 1.6D, 0.045D);
        level.sendParticles(ParticleTypes.POOF, elephant.getX(), elephant.getY() + 1.2D,
                elephant.getZ(), catchMode ? 24 : 38, 1.4D, 1.0D, 1.4D, 0.065D);
        level.playSound(null, elephant.blockPosition(), SoundEvents.GENERIC_EXTINGUISH_FIRE,
                SoundSource.HOSTILE, 1.1F, 0.48F);
    }

    private static void play(ServerLevel level, Vec3 position, ResourceLocation id, float volume, float pitch) {
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(id);
        if (sound != null) {
            level.playSound(null, BlockPos.containing(position), sound, SoundSource.NEUTRAL, volume, pitch);
        }
    }
}
