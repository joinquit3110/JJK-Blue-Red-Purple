package net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsConstructEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsCosts;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsDamage;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsEntities;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsMove;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsPlayerAnimations;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsRideControl;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One health-bearing rabbit aggregate that grows from the ground into a moving wave. */
public class RabbitWaveEntity extends TenShadowsConstructEntity {
    public static final int MODE_EMERGE = 0;
    public static final int MODE_LIFT = 1;
    public static final int MODE_SURF = 2;
    public static final int MODE_DESCEND = 3;

    private static final double RIDER_SEAT_HEIGHT = 1.15D;
    private static final double EMERGENCE_DEPTH = 1.8D;

    private static final String KEY_FALL_COVER = "RabbitFallCover";
    private static final String KEY_SPEED = "RabbitSpeed";
    private static final String KEY_LIFT = "RabbitLift";
    private static final String KEY_START_Y = "RabbitStartY";
    private static final String KEY_SUPPORT_Y = "RabbitSupportY";
    private static final String KEY_WAVE_ORIGIN_Y = "RabbitWaveOriginY";
    private static final String KEY_FORMATION_PROGRESS = "RabbitFormationProgress";
    private static final String KEY_DURATION = "RabbitDuration";
    private static final String KEY_DAMAGE = "RabbitDamage";
    private static final String KEY_KNOCKBACK = "RabbitKnockback";
    private static final String KEY_BLOCKS = "RabbitBlocks";
    private static final String KEY_HARDNESS = "RabbitHardness";
    private static final String KEY_HEADING_X = "RabbitHeadingX";
    private static final String KEY_HEADING_Z = "RabbitHeadingZ";
    private static final String KEY_COOLDOWN_STARTED = "RabbitCooldownStarted";
    private static final String KEY_CARRIED_OWNER = "RabbitCarriedOwner";
    private static final String KEY_ACTIVE_WAVE = "jjkbrp_ts_active_rabbit_wave";
    private static final String KEY_LAST_RELEASE_TICK = "jjkbrp_ts_rabbit_release_tick";
    private static final EntityDataAccessor<Boolean> FALL_COVER = SynchedEntityData.defineId(
            RabbitWaveEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> WAVE_ORIGIN_Y = SynchedEntityData.defineId(
            RabbitWaveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FORMATION_PROGRESS = SynchedEntityData.defineId(
            RabbitWaveEntity.class, EntityDataSerializers.FLOAT);

    private final Map<UUID, Long> recentHits = new HashMap<>();
    private double speed = 1.2D;
    private double liftHeight = 10.0D;
    private double startY;
    private double supportY;
    private int duration = 120;
    private float damage = 8.0F;
    private float knockback = 0.8F;
    private int blockBudget = 48;
    private float maxHardness = 1.5F;
    private Vec3 heading = new Vec3(0.0D, 0.0D, 1.0D);
    private boolean cooldownStarted;
    private boolean carriedOwner;
    private boolean finishing;

    public RabbitWaveEntity(EntityType<? extends RabbitWaveEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(FALL_COVER, false);
        entityData.define(WAVE_ORIGIN_Y, 0.0F);
        entityData.define(FORMATION_PROGRESS, 0.0F);
    }

    @Nullable
    public static RabbitWaveEntity spawnSurf(ServerLevel level, LivingEntity owner, int lift, int duration,
            double speed, double damage, float maxHardness, boolean fallCover) {
        int blockBudget = Math.max(16, duration * 2);
        return fallCover
                ? spawnFallCover(level, owner, speed, lift, duration, (float)damage, 0.8F, blockBudget,
                        maxHardness)
                : spawnSurf(level, owner, speed, lift, duration, (float)damage, 0.8F, blockBudget,
                        maxHardness);
    }

    @Nullable
    public static RabbitWaveEntity spawnFallCover(ServerLevel level, LivingEntity owner, double speed,
            double liftHeight, int duration, float damage, float knockback, int blockBudget,
            float maxHardness) {
        return spawn(level, owner, true, speed, liftHeight, duration, damage, knockback, blockBudget,
                maxHardness);
    }

    @Nullable
    public static RabbitWaveEntity spawnSurf(ServerLevel level, LivingEntity owner, double speed,
            double liftHeight, int duration, float damage, float knockback, int blockBudget,
            float maxHardness) {
        return spawn(level, owner, false, speed, liftHeight, duration, damage, knockback, blockBudget,
                maxHardness);
    }

    @Nullable
    private static RabbitWaveEntity spawn(ServerLevel level, LivingEntity owner, boolean fallCover,
            double speed, double liftHeight, int duration, float damage, float knockback, int blockBudget,
            float maxHardness) {
        if (level == null || owner == null || !owner.isAlive() || hasActiveWave(owner)) {
            return null;
        }
        RabbitWaveEntity wave = TenShadowsEntities.RABBIT_WAVE.get().create(level);
        if (wave == null) {
            return null;
        }
        Vec3 heading = TenShadowsData.horizontalLook(owner);
        double supportY = owner.getY() - RIDER_SEAT_HEIGHT;
        double groundY = findGroundY(level, owner, supportY - Math.max(3.0D, liftHeight));
        double spawnY = groundY - RIDER_SEAT_HEIGHT - EMERGENCE_DEPTH;
        wave.moveTo(owner.getX(), spawnY, owner.getZ(), owner.getYRot(), 0.0F);
        wave.setOwner(owner);
        wave.setConstructMode(MODE_EMERGE);
        wave.setFallCover(fallCover);
        wave.setWaveOriginY(groundY);
        wave.setFormationProgress(0.0F);
        wave.speed = Mth.clamp(speed, 0.1D, 2.4D);
        wave.liftHeight = fallCover ? 0.0D : Math.max(0.0D, liftHeight);
        wave.startY = spawnY;
        wave.supportY = supportY;
        wave.duration = Math.max(1, duration);
        wave.damage = (float)TenShadowsDamage.procedureDamage(owner,
                TenShadowsDamage.SourceProfile.RABBIT_ESCAPE, Math.max(0.0F, damage));
        wave.knockback = Math.max(0.0F, knockback);
        wave.blockBudget = Math.max(0, blockBudget);
        wave.maxHardness = Mth.clamp(maxHardness, 0.0F, 1.5F);
        wave.heading = heading;
        TenShadowsData.markOwned(wave, owner, 8);
        if (!level.addFreshEntity(wave)) {
            return null;
        }
        owner.getPersistentData().putUUID(KEY_ACTIVE_WAVE, wave.getUUID());
        owner.resetFallDistance();
        wave.emitGroundManifestation(level);
        return wave;
    }

    private static double findGroundY(ServerLevel level, LivingEntity owner, double fallback) {
        Vec3 probeStart = owner.position().add(0.0D, 0.25D, 0.0D);
        // Fall cover can trigger far above the terrain. A fixed 64-block ray made the aggregate
        // appear immediately below the player instead of visibly building up from the ground.
        double probeBottom = level.getMinBuildHeight() - 1.0D;
        HitResult ground = level.clip(new ClipContext(probeStart,
                new Vec3(probeStart.x, probeBottom, probeStart.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        return ground.getType() == HitResult.Type.MISS ? fallback : ground.getLocation().y;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        LivingEntity owner = owner();
        boolean cover = isFallCover();
        if (owner == null || !owner.isAlive() || !cover && tickCount >= duration || !isCrouchHeld(owner)) {
            finish(owner);
            return;
        }
        if (!cover) {
            int drain = TenShadowsRules.value(owner, TenShadowsRules.RABBIT_DRAIN, 20);
            if (!TenShadowsCosts.drainPerSecond(owner, drain)) {
                finish(owner);
                return;
            }
        }
        if (carriedOwner && constructMode() != MODE_EMERGE && !owner.isPassengerOfSameVehicle(this)) {
            if (!mountOwner(this, owner)) {
                finish(owner);
                return;
            }
        }
        owner.resetFallDistance();

        float turnAmount = cover ? 0.0F : steerToward(TenShadowsData.horizontalLook(owner));
        double drivenSpeed = speed * (1.0D - 0.2D * turnAmount);
        Vec3 motion;
        boolean catchOwnerAfterMove = false;
        boolean crestAfterMove = false;
        if (constructMode() == MODE_EMERGE) {
            double targetY = cover ? owner.getY() - RIDER_SEAT_HEIGHT : supportY;
            double remaining = targetY - getY();
            double rise = remaining <= 0.15D ? Math.max(0.0D, remaining)
                    : cover ? Mth.clamp(remaining * 0.42D, 0.45D, 3.4D)
                    : Mth.clamp(remaining * 0.34D, 0.22D, 0.62D);
            double emergeDrive = cover ? drivenSpeed * 0.22D : 0.0D;
            motion = new Vec3(heading.x * emergeDrive, rise, heading.z * emergeDrive);
            catchOwnerAfterMove = remaining <= 0.2D || getY() + rise >= targetY - 0.08D;
        } else if (constructMode() == MODE_LIFT) {
            double targetY = waveOriginY() + liftHeight - RIDER_SEAT_HEIGHT;
            double remaining = targetY - getY();
            double rise = Mth.clamp(remaining * 0.24D, 0.0D, 0.55D);
            motion = new Vec3(heading.x * drivenSpeed * 0.18D, rise,
                    heading.z * drivenSpeed * 0.18D);
            crestAfterMove = remaining <= 0.16D || getY() + rise >= targetY - 0.08D;
        } else if (constructMode() == MODE_SURF) {
            boolean startDescending = cover || tickCount >= Math.max(1, duration - 28);
            if (startDescending) {
                setConstructMode(MODE_DESCEND);
            }
            motion = new Vec3(heading.x * drivenSpeed, cover ? -0.28D : 0.0D,
                    heading.z * drivenSpeed);
        } else {
            motion = new Vec3(heading.x * drivenSpeed * 0.85D, cover ? -0.36D : -0.24D,
                    heading.z * drivenSpeed * 0.85D);
        }

        noPhysics = constructMode() == MODE_EMERGE;
        AABB breakBox = getBoundingBox().move(motion).inflate(0.5D, 0.15D, 0.5D);
        boolean canBreak = constructMode() == MODE_SURF || constructMode() == MODE_DESCEND
                || constructMode() == MODE_LIFT && waveHeight() > 1.5D;
        if (canBreak && blockBudget > 0) {
            int broken = TenShadowsData.breakBlocks((ServerLevel)level(), this, breakBox, blockBudget, maxHardness);
            blockBudget -= broken;
        }
        if (!noPhysics && !level().noCollision(this, getBoundingBox().move(motion))) {
            Vec3 climb = motion.add(0.0D, 0.65D, 0.0D);
            if (level().noCollision(this, getBoundingBox().move(climb))) {
                motion = climb;
            }
        }
        Vec3 beforeMove = position();
        setDeltaMovement(motion);
        move(MoverType.SELF, motion);
        setDeltaMovement(Vec3.ZERO);
        double requestedHorizontal = motion.horizontalDistanceSqr();
        double movedHorizontal = position().subtract(beforeMove).horizontalDistanceSqr();
        if (!noPhysics && requestedHorizontal > 0.04D && movedHorizontal < requestedHorizontal * 0.08D) {
            // An unbreakable wall should end the surf instead of leaving the rider mounted on a
            // vibrating aggregate while client/server collision corrections fight each other.
            finish(owner);
            return;
        }
        if (constructMode() == MODE_EMERGE) {
            double targetY = cover ? owner.getY() - RIDER_SEAT_HEIGHT : supportY;
            setFormationProgress((float)Mth.clamp((getY() - startY)
                    / Math.max(0.25D, targetY - startY), 0.0D, 1.0D));
        }
        if (catchOwnerAfterMove) {
            noPhysics = false;
            if (!catchOwner(owner)) {
                finish(owner);
                return;
            }
        } else if (crestAfterMove) {
            setConstructMode(MODE_SURF);
            emitCrestManifestation((ServerLevel)level());
        }
        if (constructMode() == MODE_LIFT || constructMode() == MODE_SURF
                || constructMode() == MODE_DESCEND) {
            updateGroundAnchor((ServerLevel)level());
        }
        setYRot((float)(Mth.atan2(-heading.x, heading.z) * Mth.RAD_TO_DEG));
        yBodyRot = getYRot();
        if (constructMode() != MODE_EMERGE) {
            damageContacts();
        }
        emitWaveEffects();
        setConstructProgress(Mth.clamp((float)tickCount / duration, 0.0F, 1.0F));

        if (constructMode() == MODE_DESCEND && isSurfaceImmediatelyBelow()) {
            finish(owner);
        }
    }

    private boolean catchOwner(LivingEntity owner) {
        if (!mountOwner(this, owner)) {
            return false;
        }
        carriedOwner = true;
        setFormationProgress(1.0F);
        TenShadowsPlayerAnimations.playLoop(owner, "rabbit_surf");
        emitCatchManifestation((ServerLevel)level());
        setConstructMode(isFallCover() ? MODE_DESCEND : MODE_LIFT);
        return true;
    }

    private boolean isCrouchHeld(LivingEntity owner) {
        if (tickCount <= 3) {
            return true;
        }
        CompoundTag data = owner.getPersistentData();
        if (data.getLong(TenShadowsData.KEY_INPUT_TICK) >= level().getGameTime() - 3L) {
            return data.getBoolean(TenShadowsData.KEY_INPUT_CROUCH);
        }
        return owner.isShiftKeyDown();
    }

    /** @return normalized steering effort, used to apply the intentional speed loss while turning. */
    private float steerToward(Vec3 desired) {
        float currentYaw = (float)(Mth.atan2(-heading.x, heading.z) * Mth.RAD_TO_DEG);
        float desiredYaw = (float)(Mth.atan2(-desired.x, desired.z) * Mth.RAD_TO_DEG);
        float delta = Mth.wrapDegrees(desiredYaw - currentYaw);
        float applied = Mth.clamp(delta, -4.5F, 4.5F);
        float yaw = currentYaw + applied;
        double radians = Math.toRadians(yaw);
        heading = new Vec3(-Math.sin(radians), 0.0D, Math.cos(radians));
        return Mth.clamp(Math.abs(applied) / 4.5F, 0.0F, 1.0F);
    }

    private void damageContacts() {
        if (tickCount <= 1 || constructMode() == MODE_EMERGE) {
            return;
        }
        long now = level().getGameTime();
        recentHits.entrySet().removeIf(entry -> now - entry.getValue() > 20L);
        LivingEntity owner = owner();
        if (owner == null) {
            return;
        }
        Vec3 side = new Vec3(-heading.z, 0.0D, heading.x);
        AABB contact = getBoundingBox().inflate(0.8D, 0.55D, 0.8D)
                .expandTowards(heading.scale(2.8D))
                .expandTowards(side.scale(2.3D))
                .expandTowards(side.scale(-2.3D));
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, contact,
                candidate -> candidate != this && candidate != owner && candidate.isAlive()
                        && TenShadowsData.canDamage(owner, candidate))) {
            long lastHit = recentHits.getOrDefault(target.getUUID(), Long.MIN_VALUE / 2L);
            if (now - lastHit < 10L) {
                continue;
            }
            if (!hasClearContactPath(target)) {
                continue;
            }
            TenShadowsDamage.applyFinalCurseHit((ServerLevel)level(), this, target, damage,
                    knockback, true);
            recentHits.put(target.getUUID(), now);
        }
    }

    private boolean hasClearContactPath(LivingEntity target) {
        Vec3 start = position().add(heading.scale(1.15D)).add(0.0D, 0.72D, 0.0D);
        Vec3 end = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        HitResult obstruction = level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        return obstruction.getType() == HitResult.Type.MISS
                || obstruction.getLocation().distanceToSqr(start) + 0.16D >= end.distanceToSqr(start);
    }

    private void emitWaveEffects() {
        ServerLevel serverLevel = (ServerLevel)level();
        double backX = getX() - heading.x * 1.5D;
        double backZ = getZ() - heading.z * 1.5D;
        int mode = constructMode();
        int poofCount = mode == MODE_EMERGE ? 4 : 8;
        serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                backX, Math.max(waveOriginY() + 0.08D, getY(0.5D)), backZ,
                poofCount, 1.5D, 0.55D, 1.5D, 0.04D);
        serverLevel.sendParticles(mode == MODE_EMERGE
                        ? net.minecraft.core.particles.ParticleTypes.SOUL
                        : net.minecraft.core.particles.ParticleTypes.CLOUD,
                getX(), Math.max(waveOriginY() + 0.08D, getY(0.2D)), getZ(),
                mode == MODE_EMERGE ? 5 : 9, 1.8D, 0.18D, 1.8D, 0.03D);
        if (mode == MODE_EMERGE || mode == MODE_LIFT) {
            emitRisingWave(serverLevel);
        }
        if (mode != MODE_EMERGE && (tickCount & 1) == 0) {
            emitFoamCrest(serverLevel);
        }
        if (tickCount % 5 == 0) {
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
                    getX() + heading.x * 1.6D, getY(0.65D), getZ() + heading.z * 1.6D,
                    4, 0.8D, 0.35D, 0.8D, 0.05D);
        }
        if (tickCount % 12 == 0) {
            level().playSound(null, blockPosition(), SoundEvents.RABBIT_JUMP, SoundSource.PLAYERS,
                    0.45F, 0.7F + random.nextFloat() * 0.35F);
        }
    }

    private void emitFoamCrest(ServerLevel level) {
        Vec3 side = new Vec3(-heading.z, 0.0D, heading.x);
        Vec3 crest = position().add(heading.scale(2.0D)).add(0.0D, RIDER_SEAT_HEIGHT * 0.82D, 0.0D);
        for (int sample = -3; sample <= 3; sample++) {
            Vec3 point = crest.add(side.scale(sample * 0.9D));
            level.sendParticles((sample & 1) == 0
                            ? net.minecraft.core.particles.ParticleTypes.CLOUD
                            : net.minecraft.core.particles.ParticleTypes.POOF,
                    point.x, point.y + Math.cos(sample * 0.7D) * 0.18D, point.z,
                    2, 0.24D, 0.18D, 0.24D, 0.045D);
        }
    }

    private boolean isSurfaceImmediatelyBelow() {
        return !level().noCollision(this, getBoundingBox().move(0.0D, -0.32D, 0.0D));
    }

    public boolean isFallCover() {
        return entityData.get(FALL_COVER);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        if (level().isClientSide && other != null
                && ownerId().filter(other.getUUID()::equals).isPresent()) {
            // The installed health-bar renderer hides allied entities. Server-side allegiance still
            // protects the owner from friendly fire, while the real wave keeps one visible shared bar.
            return false;
        }
        return super.isAlliedTo(other);
    }

    public double waveOriginY() {
        return entityData.get(WAVE_ORIGIN_Y);
    }

    public float formationProgress() {
        return entityData.get(FORMATION_PROGRESS);
    }

    public double waveHeight() {
        return Math.max(0.0D, getY() + RIDER_SEAT_HEIGHT - waveOriginY());
    }

    public static boolean hasActiveWave(LivingEntity owner) {
        if (owner == null || !(owner.level() instanceof ServerLevel level)) {
            return false;
        }
        CompoundTag data = owner.getPersistentData();
        if (data.hasUUID(KEY_ACTIVE_WAVE)) {
            Entity existing = level.getEntity(data.getUUID(KEY_ACTIVE_WAVE));
            if (existing instanceof RabbitWaveEntity wave && wave.isAlive()
                    && wave.ownerId().filter(owner.getUUID()::equals).isPresent()) {
                return true;
            }
            data.remove(KEY_ACTIVE_WAVE);
        }
        RabbitWaveEntity legacy = level.getEntitiesOfClass(RabbitWaveEntity.class,
                owner.getBoundingBox().inflate(128.0D), wave -> wave.isAlive()
                        && wave.ownerId().filter(owner.getUUID()::equals).isPresent())
                .stream().findFirst().orElse(null);
        if (legacy != null) {
            data.putUUID(KEY_ACTIVE_WAVE, legacy.getUUID());
            return true;
        }
        return false;
    }

    public static void ensureRiderReleaseAnimation(LivingEntity owner) {
        if (owner == null) {
            return;
        }
        CompoundTag data = owner.getPersistentData();
        long now = owner.level().getGameTime();
        if (!data.contains(KEY_LAST_RELEASE_TICK) || now - data.getLong(KEY_LAST_RELEASE_TICK) > 2L) {
            TenShadowsPlayerAnimations.playRelease(owner, "rabbit_surf_release", 10);
        }
        data.putLong(KEY_LAST_RELEASE_TICK, now);
    }

    public void finishFromController(@Nullable LivingEntity owner) {
        finish(owner);
    }

    private void finish(@Nullable LivingEntity owner) {
        if (finishing) {
            return;
        }
        finishing = true;
        boolean carried = carriedOwner || owner != null && owner.getVehicle() == this;
        if (owner != null) {
            owner.resetFallDistance();
            if (carried) {
                ensureRiderReleaseAnimation(owner);
            }
            clearActiveMarker(owner);
        }
        if (!isFallCover() && owner != null && !cooldownStarted) {
            cooldownStarted = true;
            TenShadowsCosts.startCooldown(owner, TenShadowsMove.RABBIT_SURF);
        }
        if (owner != null) {
            if (owner.getVehicle() == this) {
                TenShadowsRideControl.dismountByController(owner);
            }
            if (carried) {
                applyExitMomentum(owner);
            }
        }
        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                    getX(), getY(0.45D), getZ(), 18, 1.5D, 0.45D, 1.5D, 0.035D);
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                    getX(), getY(0.5D), getZ(), 22, 1.8D, 0.55D, 1.8D, 0.1D);
            level().playSound(null, blockPosition(), SoundEvents.GENERIC_EXTINGUISH_FIRE,
                    SoundSource.PLAYERS, 0.85F, 1.2F);
        }
        discard();
    }

    private void emitRisingWave(ServerLevel level) {
        double height = Math.max(0.35D, waveHeight());
        int samples = Mth.clamp(Mth.ceil(height / 2.5D), 2, 7);
        for (int sample = 0; sample < samples; sample++) {
            double progress = sample / (double)Math.max(1, samples - 1);
            double trail = (1.0D - progress) * Math.min(3.5D, height * 0.18D + 1.0D);
            double curl = Math.sin(progress * Math.PI) * 0.55D;
            double x = getX() - heading.x * trail - heading.z * curl;
            double y = waveOriginY() + height * progress + 0.08D;
            double z = getZ() - heading.z * trail + heading.x * curl;
            level.sendParticles((sample & 1) == 0
                            ? net.minecraft.core.particles.ParticleTypes.CLOUD
                            : net.minecraft.core.particles.ParticleTypes.POOF,
                    x, y, z, 2, 0.38D, 0.22D, 0.38D, 0.025D);
        }
    }

    private void emitGroundManifestation(ServerLevel level) {
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                getX(), waveOriginY() + 0.08D, getZ(), 26, 2.4D, 0.12D, 2.4D, 0.035D);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL,
                getX(), waveOriginY() + 0.18D, getZ(), 18, 1.8D, 0.25D, 1.8D, 0.025D);
        level.playSound(null, blockPosition(), SoundEvents.EVOKER_CAST_SPELL,
                SoundSource.PLAYERS, 0.8F, 1.35F);
    }

    private void emitCatchManifestation(ServerLevel level) {
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                getX(), getY() + RIDER_SEAT_HEIGHT, getZ(), 28, 2.3D, 0.35D, 2.3D, 0.08D);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                getX(), getY() + RIDER_SEAT_HEIGHT * 0.6D, getZ(), 20, 1.7D, 0.45D, 1.7D, 0.05D);
        level.playSound(null, blockPosition(), SoundEvents.RABBIT_JUMP,
                SoundSource.PLAYERS, 1.15F, 0.72F);
    }

    private void emitCrestManifestation(ServerLevel level) {
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                getX(), getY(0.55D), getZ(), 42, 3.5D, 1.0D, 2.4D, 0.11D);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,
                getX() + heading.x * 1.8D, getY(0.7D), getZ() + heading.z * 1.8D,
                8, 2.5D, 0.65D, 1.3D, 0.0D);
        level.playSound(null, blockPosition(), SoundEvents.PHANTOM_FLAP,
                SoundSource.PLAYERS, 1.0F, 0.72F);
    }

    private void updateGroundAnchor(ServerLevel level) {
        Vec3 from = position().add(0.0D, 0.5D, 0.0D);
        HitResult ground = level.clip(new ClipContext(from, from.add(0.0D, -64.0D, 0.0D),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (ground.getType() != HitResult.Type.MISS) {
            setWaveOriginY(ground.getLocation().y);
        }
    }

    private void applyExitMomentum(LivingEntity owner) {
        Vec3 current = owner.getDeltaMovement();
        double horizontal = isFallCover() ? Math.min(0.32D, speed * 0.35D)
                : Math.min(0.4D, speed * 0.3D);
        double vertical;
        if (owner.onGround() || isSurfaceImmediatelyBelow()) {
            vertical = Math.max(0.0D, current.y);
        } else if (isFallCover()) {
            vertical = Math.min(current.y, -0.12D);
        } else {
            vertical = Math.max(current.y, 0.05D);
        }
        owner.setDeltaMovement(heading.x * horizontal, vertical, heading.z * horizontal);
        owner.hasImpulse = true;
        owner.hurtMarked = true;
    }

    private void clearActiveMarker(LivingEntity owner) {
        CompoundTag data = owner.getPersistentData();
        if (data.hasUUID(KEY_ACTIVE_WAVE) && getUUID().equals(data.getUUID(KEY_ACTIVE_WAVE))) {
            data.remove(KEY_ACTIVE_WAVE);
        }
    }

    private static boolean mountOwner(RabbitWaveEntity wave, LivingEntity owner) {
        if (owner.isPassengerOfSameVehicle(wave)) {
            return true;
        }
        return !owner.isPassenger() && owner.startRiding(wave, true);
    }

    private void setFallCover(boolean value) {
        entityData.set(FALL_COVER, value);
    }

    private void setWaveOriginY(double value) {
        entityData.set(WAVE_ORIGIN_Y, (float)value);
    }

    private void setFormationProgress(float value) {
        entityData.set(FORMATION_PROGRESS, Mth.clamp(value, 0.0F, 1.0F));
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            finish(owner());
            return;
        }
        super.die(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Spawn overlap, suffocation and generic AoE can be evaluated before owner/faction data has
        // fully synchronized. The ground-building phase is presentation only and cannot be damaged.
        if (tickCount <= 1 || constructMode() == MODE_EMERGE || source.is(DamageTypes.IN_WALL)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty() && passenger == owner();
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction moveFunction) {
        if (hasPassenger(passenger)) {
            // heading is server-owned movement state. Derive the seat direction from synced yaw so
            // both sides place the rider at the same point instead of correcting each other every tick.
            float yaw = getYRot() * Mth.DEG_TO_RAD;
            Vec3 syncedHeading = new Vec3(-Mth.sin(yaw), 0.0D, Mth.cos(yaw));
            Vec3 seat = position().add(syncedHeading.scale(-0.35D)).add(0.0D, RIDER_SEAT_HEIGHT, 0.0D);
            moveFunction.accept(passenger, seat.x, seat.y, seat.z);
        }
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean(KEY_FALL_COVER, isFallCover());
        tag.putDouble(KEY_SPEED, speed);
        tag.putDouble(KEY_LIFT, liftHeight);
        tag.putDouble(KEY_START_Y, startY);
        tag.putDouble(KEY_SUPPORT_Y, supportY);
        tag.putDouble(KEY_WAVE_ORIGIN_Y, waveOriginY());
        tag.putFloat(KEY_FORMATION_PROGRESS, formationProgress());
        tag.putInt(KEY_DURATION, duration);
        tag.putFloat(KEY_DAMAGE, damage);
        tag.putFloat(KEY_KNOCKBACK, knockback);
        tag.putInt(KEY_BLOCKS, blockBudget);
        tag.putFloat(KEY_HARDNESS, maxHardness);
        tag.putDouble(KEY_HEADING_X, heading.x);
        tag.putDouble(KEY_HEADING_Z, heading.z);
        tag.putBoolean(KEY_COOLDOWN_STARTED, cooldownStarted);
        tag.putBoolean(KEY_CARRIED_OWNER, carriedOwner);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setFallCover(tag.getBoolean(KEY_FALL_COVER));
        speed = tag.getDouble(KEY_SPEED);
        liftHeight = tag.getDouble(KEY_LIFT);
        startY = tag.getDouble(KEY_START_Y);
        setWaveOriginY(tag.contains(KEY_WAVE_ORIGIN_Y) ? tag.getDouble(KEY_WAVE_ORIGIN_Y)
                : getY() + RIDER_SEAT_HEIGHT);
        supportY = tag.contains(KEY_SUPPORT_Y) ? tag.getDouble(KEY_SUPPORT_Y)
                : waveOriginY() - RIDER_SEAT_HEIGHT;
        duration = tag.getInt(KEY_DURATION);
        damage = tag.getFloat(KEY_DAMAGE);
        knockback = tag.getFloat(KEY_KNOCKBACK);
        blockBudget = tag.getInt(KEY_BLOCKS);
        maxHardness = tag.getFloat(KEY_HARDNESS);
        Vec3 loaded = new Vec3(tag.getDouble(KEY_HEADING_X), 0.0D, tag.getDouble(KEY_HEADING_Z));
        heading = loaded.lengthSqr() < 1.0E-6D ? new Vec3(0.0D, 0.0D, 1.0D) : loaded.normalize();
        cooldownStarted = tag.getBoolean(KEY_COOLDOWN_STARTED);
        carriedOwner = tag.getBoolean(KEY_CARRIED_OWNER) || constructMode() != MODE_EMERGE;
        setFormationProgress(tag.contains(KEY_FORMATION_PROGRESS)
                ? tag.getFloat(KEY_FORMATION_PROGRESS)
                : constructMode() == MODE_EMERGE ? constructProgress() : 1.0F);
    }
}
