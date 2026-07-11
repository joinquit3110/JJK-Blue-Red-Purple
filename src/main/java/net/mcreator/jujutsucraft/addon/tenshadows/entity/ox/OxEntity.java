package net.mcreator.jujutsucraft.addon.tenshadows.entity.ox;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.mcreator.jujutsucraft.addon.combat.ComboConstants;
import net.mcreator.jujutsucraft.addon.combat.ComboHandler;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsConstructEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsCosts;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsDamage;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsEntities;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsMove;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsSounds;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsPlayerAnimations;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsRideControl;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Piercing Ox construct used by the finite charge and sustained player-ride variants. */
public class OxEntity extends TenShadowsConstructEntity {
    public static final int MODE_CHARGE = 0;
    public static final int MODE_RIDE = 1;
    private static final double RIDE_SEAT_HEIGHT = 1.72D;
    private static final double RIDE_SEAT_BACK = 0.34D;

    private static final String KEY_SPEED = "OxSpeed";
    private static final String KEY_DAMAGE = "OxDamage";
    private static final String KEY_KNOCKBACK = "OxKnockback";
    private static final String KEY_RADIUS = "OxRadius";
    private static final String KEY_DURATION = "OxDuration";
    private static final String KEY_BLOCKS = "OxBlocks";
    private static final String KEY_HARDNESS = "OxHardness";
    private static final String KEY_TURN = "OxTurn";
    private static final String KEY_ORIGIN_X = "OxOriginX";
    private static final String KEY_ORIGIN_Y = "OxOriginY";
    private static final String KEY_ORIGIN_Z = "OxOriginZ";
    private static final String KEY_HEADING_X = "OxHeadingX";
    private static final String KEY_HEADING_Z = "OxHeadingZ";
    private static final String KEY_COOLDOWN_STARTED = "OxCooldownStarted";
    private static final String KEY_VERTICAL_SPEED = "OxVerticalSpeed";
    private static final String KEY_DAMAGE_MULTIPLIER = "OxDamageMultiplier";
    private static final String KEY_RIDE_ELAPSED = "OxRideElapsed";
    private static final EntityDataAccessor<Float> DAMAGE_MULTIPLIER = SynchedEntityData.defineId(
            OxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> MOMENTUM_TREND = SynchedEntityData.defineId(
            OxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> CE_DRAIN_PER_SECOND = SynchedEntityData.defineId(
            OxEntity.class, EntityDataSerializers.FLOAT);

    private final Map<UUID, Long> recentHits = new HashMap<>();
    private double speed = 1.5D;
    private float damage = 20.0F;
    private float knockback = 2.0F;
    private double maxRadius = 40.0D;
    private int duration = 120;
    private int blockBudget = 16;
    private float maxHardness = 3.0F;
    private float maxTurnDegrees = 6.0F;
    private Vec3 origin = Vec3.ZERO;
    private Vec3 heading = new Vec3(0.0D, 0.0D, 1.0D);
    private boolean releaseAnimationSent;
    private boolean cooldownStarted;
    private double verticalSpeed;
    private int stuckTicks;
    private int rideElapsedTicks;

    public OxEntity(EntityType<? extends OxEntity> type, Level level) {
        super(type, level);
        setNoGravity(false);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DAMAGE_MULTIPLIER, 1.0F);
        entityData.define(MOMENTUM_TREND, 0);
        entityData.define(CE_DRAIN_PER_SECOND, 0.0F);
    }

    /** Synced final multiplier applied after the original JujutsuCraft damage scaling. */
    public float getDamageMultiplier() {
        float value = entityData.get(DAMAGE_MULTIPLIER);
        return Float.isFinite(value) ? Math.max(0.5F, value) : 1.0F;
    }

    public int getDamageMultiplierPercent() {
        return Math.max(0, Math.round(getDamageMultiplier() * 100.0F));
    }

    /** -1 means cornering/loss, 0 neutral, and +1 straight-line gain. */
    public int getMomentumTrend() {
        return Mth.clamp(entityData.get(MOMENTUM_TREND), -1, 1);
    }

    public float getCurrentCeDrainPerSecond() {
        float value = entityData.get(CE_DRAIN_PER_SECOND);
        return Float.isFinite(value) ? Math.max(0.0F, value) : 0.0F;
    }

    public float getCeDrainPerSecond() {
        return getCurrentCeDrainPerSecond();
    }

    @Nullable
    public static OxEntity spawnCharge(ServerLevel level, LivingEntity owner, @Nullable LivingEntity target,
            Vec3 aimDirection, double speed, double damage, int radius, int breakBudget) {
        return spawnCharge(level, owner, target, aimDirection, speed, (float)damage, 2.0F, radius, 180,
                breakBudget, 12.0F);
    }

    @Nullable
    public static OxEntity spawnCharge(ServerLevel level, LivingEntity owner, @Nullable LivingEntity target,
            Vec3 aimDirection, double speed, float damage, float knockback, double maxRadius, int duration,
            int blockBudget, float maxHardness) {
        return spawn(level, owner, target, aimDirection, MODE_CHARGE, speed, damage, knockback, maxRadius,
                duration, blockBudget, maxHardness, 6.0F);
    }

    @Nullable
    public static OxEntity spawnRide(ServerLevel level, LivingEntity owner, double speed, double damage,
            float steerDegrees, int breakBudget) {
        return spawnRide(level, owner, TenShadowsData.horizontalLook(owner), speed, (float)damage, 2.0F,
                breakBudget, 50.0F, steerDegrees);
    }

    @Nullable
    public static OxEntity spawnRide(ServerLevel level, LivingEntity owner, Vec3 aimDirection, double speed,
            float damage, float knockback, int blockBudget, float maxHardness, float maxTurnDegrees) {
        // Ride lifetime is channel-driven; radius and duration only constrain the non-ride charge.
        OxEntity ox = spawn(level, owner, null, aimDirection, MODE_RIDE, speed, damage, knockback,
                Double.MAX_VALUE, Integer.MAX_VALUE, blockBudget, maxHardness, maxTurnDegrees);
        if (ox != null) {
            if (!owner.startRiding(ox, true)) {
                ox.discard();
                return null;
            }
            TenShadowsPlayerAnimations.playLoop(owner, "ox_ride");
        }
        return ox;
    }

    @Nullable
    private static OxEntity spawn(ServerLevel level, LivingEntity owner, @Nullable LivingEntity target,
            Vec3 aimDirection, int mode, double speed, float damage, float knockback, double maxRadius,
            int duration, int blockBudget, float maxHardness, float maxTurnDegrees) {
        OxEntity ox = TenShadowsEntities.OX.get().create(level);
        if (ox == null) {
            return null;
        }
        Vec3 direction = flatten(aimDirection, TenShadowsData.horizontalLook(owner));
        Vec3 spawn = owner.position().add(direction.scale(1.4D));
        ox.moveTo(spawn.x, spawn.y, spawn.z, owner.getYRot(), 0.0F);
        ox.setOwner(owner);
        ox.setConstructMode(mode);
        ox.origin = spawn;
        ox.heading = direction;
        ox.speed = Mth.clamp(speed, 0.1D, 3.0D);
        ox.damage = Math.max(0.0F, damage);
        ox.knockback = Math.max(0.0F, knockback);
        ox.maxRadius = Math.max(2.0D, maxRadius);
        ox.duration = Math.max(1, duration);
        ox.blockBudget = Math.max(0, blockBudget);
        ox.maxHardness = Math.max(0.0F, maxHardness);
        ox.maxTurnDegrees = Mth.clamp(maxTurnDegrees, 0.0F, 45.0F);
        ox.setMaxUpStep(mode == MODE_RIDE ? 0.9F : 0.75F);
        TenShadowsData.markOwned(ox, owner, 10);
        if (!level.addFreshEntity(ox)) {
            ox.discard();
            return null;
        }
        level.playSound(null, ox.blockPosition(), TenShadowsSounds.OX_RUMBLE.get(), SoundSource.PLAYERS,
                1.0F, mode == MODE_RIDE ? 0.72F : 0.82F);
        level.playSound(null, ox.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.85F, 0.82F);
        return ox;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        LivingEntity owner = owner();
        boolean rideMode = constructMode() == MODE_RIDE;
        if (owner == null || !owner.isAlive()
                || !rideMode && (tickCount >= duration
                        || position().distanceToSqr(origin) >= maxRadius * maxRadius)) {
            finish();
            return;
        }

        float rideTurnDegrees = 0.0F;
        if (rideMode) {
            if (!isRideHeld(owner) || owner.hasEffect(JujutsucraftModMobEffects.STUN.get())
                    || owner.getPersistentData().getBoolean(ComboConstants.KEY_BEATDOWN_LOCKED)
                    || ComboHandler.isBeatdownVictim(owner)
                    || !owner.getPersistentData().getString("jjkbrp_grabbed_by").isEmpty()) {
                finish();
                return;
            }
            double drain = OxMomentum.cePerSecond(
                    TenShadowsRules.value(owner, TenShadowsRules.OX_RIDE_DRAIN, 20),
                    rideElapsedTicks,
                    TenShadowsRules.value(owner, TenShadowsRules.OX_RIDE_DRAIN_GROWTH_PERCENT, 15));
            entityData.set(CE_DRAIN_PER_SECOND, (float)Math.min(Float.MAX_VALUE, drain));
            if (!TenShadowsCosts.spend(owner, drain / 20.0D)) {
                finish();
                return;
            }
            if (rideElapsedTicks < Integer.MAX_VALUE) {
                rideElapsedTicks++;
            }
            // A forced/manual passenger removal ends the channel instead of remounting the player.
            if (!owner.isPassengerOfSameVehicle(this)) {
                finish();
                return;
            }
            // Re-acquire the static loop if client tracking/resources recreated the animation layer.
            if (tickCount % 20 == 0) {
                TenShadowsPlayerAnimations.playLoop(owner, "ox_ride");
            }
            rideTurnDegrees = steerFromStrafeInput(owner);
            owner.resetFallDistance();
        }

        Vec3 motion;
        if (onGround()) {
            verticalSpeed = 0.0D;
        } else {
            verticalSpeed = Math.max(-0.55D, verticalSpeed - 0.08D);
        }
        motion = new Vec3(heading.x * speed, verticalSpeed, heading.z * speed);
        AABB projected = getBoundingBox().move(motion.add(heading.scale(0.8D)));
        double horizontalInflation = constructMode() == MODE_RIDE ? 1.1D : 0.7D;
        // Keep the support layer intact so the budget is spent on actual obstacles in front.
        AABB breakBox = new AABB(projected.minX - horizontalInflation, getY() + 0.08D,
                projected.minZ - horizontalInflation, projected.maxX + horizontalInflation,
                getY() + getBbHeight() + 0.8D, projected.maxZ + horizontalInflation);
        int broken = 0;
        if (blockBudget > 0) {
            int perTickBudget = Math.min(blockBudget, constructMode() == MODE_RIDE ? 32 : 20);
            broken = TenShadowsData.breakBlocks((ServerLevel)level(), this, breakBox, perTickBudget, maxHardness);
            if (broken > 0) {
                emitBlockImpact(broken);
            }
        }
        double intendedHorizontalSqr = motion.horizontalDistanceSqr();
        motion = resolveRemainingCollision(motion);
        verticalSpeed = motion.y;
        Vec3 beforeMove = position();
        setDeltaMovement(motion);
        move(MoverType.SELF, motion);
        if ((verticalCollision && verticalSpeed > 0.0D) || onGround()) {
            verticalSpeed = 0.0D;
        }
        setDeltaMovement(Vec3.ZERO);
        double movedX = getX() - beforeMove.x;
        double movedZ = getZ() - beforeMove.z;
        double movedHorizontal = new Vec3(movedX, 0.0D, movedZ).length();
        if (rideMode) {
            double expectedHorizontal = Math.sqrt(intendedHorizontalSqr);
            boolean madeForwardProgress = OxMomentum.madeForwardProgress(
                    movedX, movedZ, heading.x, heading.z, expectedHorizontal, 0.4D);
            updateRideMomentum(owner, rideTurnDegrees, madeForwardProgress);
        }
        if (intendedHorizontalSqr > 0.04D && movedHorizontal < Math.min(0.32D, speed * 0.22D)) {
            stuckTicks++;
            if (stuckTicks == 1 || stuckTicks % 3 == 0) {
                emitBlockedImpact();
            }
            if (stuckTicks >= 10) {
                finish();
                return;
            }
        } else if (movedHorizontal > 0.12D || broken > 0) {
            stuckTicks = 0;
        }
        setYRot((float)(Mth.atan2(-heading.x, heading.z) * Mth.RAD_TO_DEG));
        yBodyRot = getYRot();
        damageContacts();
        emitChargeEffects(beforeMove);
        setConstructProgress(rideMode ? 1.0F : Mth.clamp((float)tickCount / duration, 0.0F, 1.0F));
    }

    private boolean isRideHeld(LivingEntity owner) {
        if (tickCount <= 3) {
            return true;
        }
        CompoundTag data = owner.getPersistentData();
        long inputTick = data.getLong(TenShadowsData.KEY_INPUT_TICK);
        if (inputTick >= level().getGameTime() - 3L) {
            return data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH);
        }
        return owner.isShiftKeyDown();
    }

    private float steerFromStrafeInput(LivingEntity owner) {
        CompoundTag data = owner.getPersistentData();
        long inputTick = data.getLong(TenShadowsData.KEY_INPUT_TICK);
        float strafe = inputTick >= level().getGameTime() - 3L
                ? Mth.clamp(data.getFloat(TenShadowsData.KEY_INPUT_STRAFE), -1.0F, 1.0F)
                : 0.0F;
        if (Math.abs(strafe) < 0.05F || maxTurnDegrees <= 0.0F) {
            return 0.0F;
        }
        float appliedDegrees = OxMomentum.steeringDegrees(strafe, maxTurnDegrees);
        if (appliedDegrees == 0.0F) {
            return 0.0F;
        }
        float currentYaw = (float)(Mth.atan2(-heading.x, heading.z) * Mth.RAD_TO_DEG);
        float yaw = currentYaw + appliedDegrees;
        double radians = Math.toRadians(yaw);
        heading = new Vec3(-Math.sin(radians), 0.0D, Math.cos(radians));
        return Math.abs(appliedDegrees);
    }

    private void updateRideMomentum(LivingEntity owner, float turnDegrees, boolean canGain) {
        float tolerance = TenShadowsRules.value(owner,
                TenShadowsRules.OX_RIDE_STRAIGHT_TOLERANCE_TENTHS, 5) / 10.0F;
        float gain = TenShadowsRules.value(owner,
                TenShadowsRules.OX_RIDE_DAMAGE_GAIN_PERCENT, 12);
        float turnLoss = TenShadowsRules.value(owner,
                TenShadowsRules.OX_RIDE_TURN_LOSS_PERCENT, 5);
        float minimum = Math.max(50, TenShadowsRules.value(owner,
                TenShadowsRules.OX_RIDE_MIN_DAMAGE_PERCENT, 50));
        entityData.set(DAMAGE_MULTIPLIER, OxMomentum.updateDamageMultiplier(
                getDamageMultiplier(), turnDegrees, tolerance, gain, turnLoss, minimum, canGain));
        entityData.set(MOMENTUM_TREND, OxMomentum.trend(
                turnDegrees, tolerance, gain, turnLoss, canGain));
    }

    private void damageContacts() {
        long now = level().getGameTime();
        recentHits.entrySet().removeIf(entry -> now - entry.getValue() > 20L);
        LivingEntity owner = owner();
        if (owner == null) {
            return;
        }
        boolean rideMode = constructMode() == MODE_RIDE;
        AABB contact = getBoundingBox().inflate(rideMode ? 1.35D : 0.8D,
                rideMode ? 0.9D : 0.8D, rideMode ? 1.35D : 0.8D)
                .expandTowards(heading.scale(rideMode ? 1.25D : 0.45D));
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, contact,
                candidate -> candidate.isAlive() && TenShadowsData.canDamage(owner, candidate))) {
            long lastHit = recentHits.getOrDefault(target.getUUID(), Long.MIN_VALUE / 2L);
            if (now - lastHit < 8L) {
                continue;
            }
            double scaledDamage = damage * (constructMode() == MODE_RIDE ? getDamageMultiplier() : 1.0F);
            float contactDamage = (float)Math.min(Float.MAX_VALUE, Math.max(0.0D, scaledDamage));
            if (TenShadowsDamage.applyFinalCurseHit((ServerLevel)level(), this, target,
                    contactDamage, knockback, true)) {
                recentHits.put(target.getUUID(), now);
                ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION,
                        target.getX(), target.getY(0.5D), target.getZ(), 2, 0.35D, 0.35D, 0.35D, 0.02D);
                level().playSound(null, target.blockPosition(), SoundEvents.RAVAGER_ATTACK,
                        SoundSource.PLAYERS, 0.9F, 0.85F + random.nextFloat() * 0.2F);
            }
        }
    }

    private void emitChargeEffects(Vec3 previousPosition) {
        ServerLevel serverLevel = (ServerLevel)level();
        if (constructMode() == MODE_CHARGE) {
            emitFiniteChargeTrail(serverLevel, previousPosition, position());
            if (tickCount % 7 == 0) {
                level().playSound(null, blockPosition(), SoundEvents.RAVAGER_STEP, SoundSource.PLAYERS,
                        2.4F, 0.72F + random.nextFloat() * 0.12F);
            }
            if (tickCount % 20 == 0) {
                level().playSound(null, blockPosition(), TenShadowsSounds.OX_RUMBLE.get(),
                        SoundSource.PLAYERS, 2.2F, 0.62F);
            }
            return;
        }
        serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                getX() - heading.x * 1.4D, getY(0.45D), getZ() - heading.z * 1.4D,
                4, 0.5D, 0.3D, 0.5D, 0.02D);
        serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.ASH,
                getX(), getY(0.15D), getZ(), 5, 0.9D, 0.12D, 0.9D, 0.03D);
        if (tickCount % 7 == 0) {
            level().playSound(null, blockPosition(), SoundEvents.RAVAGER_STEP, SoundSource.PLAYERS,
                    0.65F, 0.8F + random.nextFloat() * 0.15F);
        }
    }

    private void emitFiniteChargeTrail(ServerLevel serverLevel, Vec3 from, Vec3 to) {
        double distance = from.distanceTo(to);
        int samples = Mth.clamp((int)Math.ceil(distance / 0.32D), 1, 12);
        for (int sample = 0; sample <= samples; sample++) {
            Vec3 point = from.lerp(to, sample / (double)samples).subtract(heading.scale(0.72D));
            sendChargeParticle(serverLevel, net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    point.x, point.y + 0.42D, point.z, 2, 0.42D, 0.24D, 0.42D, 0.018D);
            sendChargeParticle(serverLevel, net.minecraft.core.particles.ParticleTypes.ASH,
                    point.x, point.y + 0.12D, point.z, 2, 0.72D, 0.1D, 0.72D, 0.025D);
            if ((tickCount + sample & 1) == 0) {
                sendChargeParticle(serverLevel, net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL,
                        point.x, point.y + 0.34D, point.z, 1, 0.52D, 0.22D, 0.52D, 0.045D);
            }
        }
    }

    private void sendChargeParticle(ServerLevel serverLevel, ParticleOptions particle,
            double x, double y, double z, int count, double spreadX, double spreadY, double spreadZ,
            double speed) {
        serverLevel.sendParticles(particle, x, y, z, count, spreadX, spreadY, spreadZ, speed);
        LivingEntity owner = owner();
        if (owner instanceof ServerPlayer player && player.distanceToSqr(x, y, z) > 784.0D) {
            serverLevel.sendParticles(player, particle, true, x, y, z, count,
                    spreadX, spreadY, spreadZ, speed);
        }
    }

    private Vec3 resolveRemainingCollision(Vec3 motion) {
        if (level().noCollision(this, getBoundingBox().move(motion))) {
            return motion;
        }
        Vec3 horizontal = new Vec3(motion.x, 0.0D, motion.z);
        if (level().noCollision(this, getBoundingBox().move(horizontal))) {
            // A downward probe touching the support block must not erase forward momentum.
            return horizontal;
        }
        // Preserve the requested motion and let vanilla's bounded maxUpStep/collision resolver handle
        // slabs and low ledges. No custom positive-Y impulse is introduced, so walls cannot launch it.
        return motion;
    }

    private void emitBlockImpact(int broken) {
        ServerLevel serverLevel = (ServerLevel)level();
        Vec3 front = position().add(heading.scale(1.35D)).add(0.0D, getBbHeight() * 0.45D, 0.0D);
        int force = Mth.clamp(broken * 2, 8, 36);
        serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                front.x, front.y, front.z, force, 1.0D, 0.7D, 1.0D, 0.16D);
        serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION,
                front.x, front.y, front.z, Math.min(5, 1 + broken / 4), 0.65D, 0.45D, 0.65D, 0.03D);
        if (tickCount % 2 == 0) {
            level().playSound(null, blockPosition(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR,
                    SoundSource.PLAYERS, 1.15F, 0.68F + random.nextFloat() * 0.12F);
            level().playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE,
                    SoundSource.PLAYERS, 0.55F, 0.78F);
        }
    }

    private void emitBlockedImpact() {
        ServerLevel serverLevel = (ServerLevel)level();
        Vec3 front = position().add(heading.scale(1.15D)).add(0.0D, getBbHeight() * 0.45D, 0.0D);
        serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                front.x, front.y, front.z, 14, 0.8D, 0.55D, 0.8D, 0.09D);
        serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
                front.x, front.y, front.z, 12, 0.7D, 0.5D, 0.7D, 0.2D);
        level().playSound(null, blockPosition(), SoundEvents.RAVAGER_ATTACK,
                SoundSource.PLAYERS, 1.0F, 0.65F);
    }

    private void finish() {
        LivingEntity owner = owner();
        boolean rideMode = constructMode() == MODE_RIDE;
        if (rideMode && owner != null && !releaseAnimationSent) {
            releaseAnimationSent = true;
            TenShadowsPlayerAnimations.playRelease(owner, "ox_ride_release", 10);
        }
        if (rideMode && owner != null && !cooldownStarted) {
            cooldownStarted = true;
            TenShadowsCosts.startCooldown(owner, TenShadowsMove.OX_RIDE);
        }
        if (owner != null && owner.getVehicle() == this) {
            TenShadowsRideControl.dismountByController(owner);
            owner.setDeltaMovement(new Vec3(heading.x * Math.min(0.55D, speed * 0.3D), 0.05D,
                    heading.z * Math.min(0.55D, speed * 0.3D)));
            owner.resetFallDistance();
            owner.hasImpulse = true;
            owner.hurtMarked = true;
        }
        if (level() instanceof ServerLevel serverLevel) {
            emitDismissParticle(serverLevel, owner, net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                    getX(), getY(0.5D), getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
            emitDismissParticle(serverLevel, owner, net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL,
                    getX(), getY(0.55D), getZ(), rideMode ? 44 : 72, 1.55D, 0.9D, 1.55D, 0.16D);
            emitDismissParticle(serverLevel, owner, net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                    getX(), getY(0.45D), getZ(), rideMode ? 24 : 38, 1.35D, 0.7D, 1.35D, 0.045D);
            emitDismissParticle(serverLevel, owner, net.minecraft.core.particles.ParticleTypes.POOF,
                    getX(), getY(0.5D), getZ(), rideMode ? 18 : 30, 1.5D, 0.65D, 1.5D, 0.11D);
            if (rideMode) {
                level().playSound(null, blockPosition(), SoundEvents.GENERIC_EXTINGUISH_FIRE,
                        SoundSource.PLAYERS, 1.0F, 0.7F);
                level().playSound(null, blockPosition(), TenShadowsSounds.SHADOW_LAUNCH.get(),
                        SoundSource.PLAYERS, 0.85F, 0.48F);
            } else {
                level().playSound(null, blockPosition(), SoundEvents.END_GATEWAY_SPAWN,
                        SoundSource.PLAYERS, 5.0F, 0.55F);
                level().playSound(null, blockPosition(), SoundEvents.GENERIC_EXTINGUISH_FIRE,
                        SoundSource.PLAYERS, 3.2F, 0.62F);
            }
        }
        discard();
    }

    private void emitDismissParticle(ServerLevel serverLevel, @Nullable LivingEntity owner,
            ParticleOptions particle, double x, double y, double z, int count,
            double spreadX, double spreadY, double spreadZ, double speed) {
        serverLevel.sendParticles(particle, x, y, z, count, spreadX, spreadY, spreadZ, speed);
        if (constructMode() == MODE_CHARGE && owner instanceof ServerPlayer player
                && player.distanceToSqr(x, y, z) > 784.0D) {
            serverLevel.sendParticles(player, particle, true, x, y, z, count,
                    spreadX, spreadY, spreadZ, speed);
        }
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            finish();
            return;
        }
        super.die(source);
    }

    private static Vec3 flatten(Vec3 direction, Vec3 fallback) {
        if (direction == null || !Double.isFinite(direction.x) || !Double.isFinite(direction.z)) {
            direction = fallback;
        }
        if (fallback == null || !Double.isFinite(fallback.x) || !Double.isFinite(fallback.z)) {
            fallback = new Vec3(0.0D, 0.0D, 1.0D);
        }
        Vec3 flat = new Vec3(direction.x, 0.0D, direction.z);
        if (flat.lengthSqr() < 1.0E-6D) {
            flat = new Vec3(fallback.x, 0.0D, fallback.z);
        }
        return flat.lengthSqr() < 1.0E-6D ? new Vec3(0.0D, 0.0D, 1.0D) : flat.normalize();
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return constructMode() == MODE_RIDE && getPassengers().isEmpty() && passenger == owner();
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction moveFunction) {
        if (hasPassenger(passenger)) {
            double radians = Math.toRadians(getYRot());
            Vec3 syncedForward = new Vec3(-Math.sin(radians), 0.0D, Math.cos(radians));
            Vec3 seat = position().add(syncedForward.scale(-RIDE_SEAT_BACK))
                    .add(0.0D, RIDE_SEAT_HEIGHT, 0.0D);
            moveFunction.accept(passenger, seat.x, seat.y, seat.z);
            if (passenger instanceof LivingEntity living) {
                // Lock only the rendered body/head. The player's YRot remains camera-controlled.
                living.setYBodyRot(getYRot());
                living.yBodyRotO = getYRot();
                living.setYHeadRot(getYRot());
                living.yHeadRotO = getYRot();
            }
        }
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble(KEY_SPEED, speed);
        tag.putFloat(KEY_DAMAGE, damage);
        tag.putFloat(KEY_KNOCKBACK, knockback);
        tag.putDouble(KEY_RADIUS, maxRadius);
        tag.putInt(KEY_DURATION, duration);
        tag.putInt(KEY_BLOCKS, blockBudget);
        tag.putFloat(KEY_HARDNESS, maxHardness);
        tag.putFloat(KEY_TURN, maxTurnDegrees);
        tag.putDouble(KEY_ORIGIN_X, origin.x);
        tag.putDouble(KEY_ORIGIN_Y, origin.y);
        tag.putDouble(KEY_ORIGIN_Z, origin.z);
        tag.putDouble(KEY_HEADING_X, heading.x);
        tag.putDouble(KEY_HEADING_Z, heading.z);
        tag.putBoolean(KEY_COOLDOWN_STARTED, cooldownStarted);
        tag.putDouble(KEY_VERTICAL_SPEED, verticalSpeed);
        tag.putFloat(KEY_DAMAGE_MULTIPLIER, getDamageMultiplier());
        tag.putInt(KEY_RIDE_ELAPSED, rideElapsedTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        speed = finiteOr(tag.getDouble(KEY_SPEED), 1.5D);
        damage = nonNegativeFinite(tag.getFloat(KEY_DAMAGE), 20.0F);
        knockback = nonNegativeFinite(tag.getFloat(KEY_KNOCKBACK), 2.0F);
        maxRadius = nonNegativeFinite(tag.getDouble(KEY_RADIUS), 40.0D);
        duration = tag.getInt(KEY_DURATION);
        blockBudget = tag.getInt(KEY_BLOCKS);
        maxHardness = nonNegativeFinite(tag.getFloat(KEY_HARDNESS), 3.0F);
        maxTurnDegrees = nonNegativeFinite(tag.getFloat(KEY_TURN), 6.0F);
        origin = finiteVec(tag.getDouble(KEY_ORIGIN_X), tag.getDouble(KEY_ORIGIN_Y),
                tag.getDouble(KEY_ORIGIN_Z), position());
        heading = flatten(finiteVec(tag.getDouble(KEY_HEADING_X), 0.0D, tag.getDouble(KEY_HEADING_Z),
                new Vec3(0.0D, 0.0D, 1.0D)),
                new Vec3(0.0D, 0.0D, 1.0D));
        cooldownStarted = tag.getBoolean(KEY_COOLDOWN_STARTED);
        verticalSpeed = finiteOr(tag.getDouble(KEY_VERTICAL_SPEED), 0.0D);
        entityData.set(DAMAGE_MULTIPLIER, tag.contains(KEY_DAMAGE_MULTIPLIER)
                ? Math.max(0.5F, nonNegativeFinite(tag.getFloat(KEY_DAMAGE_MULTIPLIER), 1.0F)) : 1.0F);
        entityData.set(MOMENTUM_TREND, 0);
        rideElapsedTicks = Math.max(0, tag.getInt(KEY_RIDE_ELAPSED));
        entityData.set(CE_DRAIN_PER_SECOND, 0.0F);
    }

    private static double finiteOr(double value, double fallback) {
        return Double.isFinite(value) ? value : fallback;
    }

    private static float nonNegativeFinite(float value, float fallback) {
        return Float.isFinite(value) ? Math.max(0.0F, value) : fallback;
    }

    private static double nonNegativeFinite(double value, double fallback) {
        return Double.isFinite(value) ? Math.max(0.0D, value) : fallback;
    }

    private static Vec3 finiteVec(double x, double y, double z, Vec3 fallback) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                ? new Vec3(x, y, z) : fallback;
    }
}
