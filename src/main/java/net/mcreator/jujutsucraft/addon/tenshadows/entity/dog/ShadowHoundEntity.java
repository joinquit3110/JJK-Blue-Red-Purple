package net.mcreator.jujutsucraft.addon.tenshadows.entity.dog;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsConstructEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsDamage;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsEntities;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** One member of the staggered incomplete Divine Dog barrage. */
public final class ShadowHoundEntity extends TenShadowsConstructEntity {
    private static final EntityDataAccessor<Integer> BARRAGE_STYLE = SynchedEntityData.defineId(
            ShadowHoundEntity.class, EntityDataSerializers.INT);
    private static final double DEFAULT_BARRAGE_SPEED = 1.55D;
    private static final int DEFAULT_MAXIMUM_LIFETIME = 100;
    private static final int DEFAULT_STAGGER_TICKS = 4;
    public static final int PHASE_STAGGER = 0;
    public static final int PHASE_LEAP = 1;
    public static final int PHASE_AIR_RUN = 2;
    public static final int PHASE_DIVE = 3;

    private final Set<UUID> piercedTargets = new HashSet<>();
    private Vec3 launchOrigin = Vec3.ZERO;
    private Vec3 aimPoint = Vec3.ZERO;
    private Vec3 diveVelocity = Vec3.ZERO;
    private double damage = 12.0D;
    private double speed = 1.55D;
    private double zoneRadius = 3.0D;
    private int zoneLifetime = 120;
    private int maximumLifetime = 100;
    private int spawnDelay;
    private int phaseTicks;
    private int age;
    private double maximumTravelDistance = 100.0D;

    public ShadowHoundEntity(EntityType<? extends ShadowHoundEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(BARRAGE_STYLE, 0);
    }

    public int barrageStyle() {
        return Mth.clamp(entityData.get(BARRAGE_STYLE), 0, 2);
    }

    private void setBarrageStyle(int style) {
        entityData.set(BARRAGE_STYLE, Mth.clamp(style, 0, 2));
    }

    /**
     * Spawns all three hounds. Damage is expected to already include the desired Divine Dog multiplier.
     */
    public static boolean spawnBarrage(ServerLevel level, LivingEntity owner, @Nullable LivingEntity target,
                                    Vec3 fallbackAim, double damage, double zoneRadius, int zoneLifetime) {
        return spawnBarrage(level, owner, target, fallbackAim, damage, DEFAULT_BARRAGE_SPEED,
                DEFAULT_MAXIMUM_LIFETIME, zoneRadius, zoneLifetime, DEFAULT_STAGGER_TICKS);
    }

    /** Full movement-tuning overload for tests and non-standard callers. */
    public static boolean spawnBarrage(ServerLevel level, LivingEntity owner, @Nullable LivingEntity target,
                                    Vec3 fallbackAim, double damage, double speed, int maximumLifetime,
                                    double zoneRadius, int zoneLifetime, int staggerTicks) {
        if (level == null || owner == null || !owner.isAlive()) {
            return false;
        }
        Vec3 forward = TenShadowsData.horizontalLook(owner);
        Vec3 side = new Vec3(-forward.z, 0.0D, forward.x);
        Vec3 center = owner.position().subtract(forward.scale(2.2D));
        Vec3 resolvedAim = target != null && target.isAlive() && TenShadowsData.isHostile(owner, target)
                ? target.getBoundingBox().getCenter()
                : clampAimToFirstBlock(level, owner, fallbackAim);
        double travelLimit = Math.max(12.0D, owner.getEyePosition().distanceTo(resolvedAim) + 7.0D);
        List<ShadowHoundEntity> spawned = new ArrayList<>(3);
        for (int index = 0; index < 3; index++) {
            ShadowHoundEntity hound = TenShadowsEntities.SHADOW_HOUND.get().create(level);
            if (hound == null) {
                spawned.forEach(ShadowHoundEntity::discard);
                return false;
            }
            double sideOffset = (index - 1) * 1.35D;
            Vec3 spawn = center.add(side.scale(sideOffset)).add(0.0D, 0.2D, 0.0D);
            hound.setOwner(owner);
            hound.setTargetEntity(target);
            TenShadowsData.markOwned(hound, owner, 2);
            hound.launchOrigin = spawn;
            hound.aimPoint = resolvedAim;
            hound.maximumTravelDistance = travelLimit;
            hound.damage = Math.max(0.0D, damage);
            hound.speed = Math.max(0.2D, speed * (0.92D + index * 0.08D));
            hound.maximumLifetime = Math.max(30, maximumLifetime);
            hound.zoneRadius = Math.max(0.5D, zoneRadius);
            hound.zoneLifetime = Math.max(1, zoneLifetime);
            hound.spawnDelay = Math.max(0, staggerTicks) * index;
            hound.setBarrageStyle(index);
            hound.setPos(spawn.x, spawn.y, spawn.z);
            hound.setYRot(owner.getYRot());
            hound.setYBodyRot(owner.getYRot());
            if (!level.addFreshEntity(hound)) {
                hound.discard();
                spawned.forEach(ShadowHoundEntity::discard);
                return false;
            }
            spawned.add(hound);
            level.sendParticles(ParticleTypes.SQUID_INK, spawn.x, spawn.y + 0.45D, spawn.z,
                    16, 0.55D, 0.38D, 0.55D, 0.025D);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, spawn.x, spawn.y + 0.4D, spawn.z,
                    22, 0.72D, 0.45D, 0.72D, 0.035D);
            if (index == 0) {
                playOriginalHowl(level, spawn, 2.0F, 1.0F);
            }
        }
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            return;
        }
        if (!(level() instanceof ServerLevel serverLevel)) {
            discard();
            return;
        }
        LivingEntity owner = owner();
        if (owner == null || !owner.isAlive()) {
            dismiss(serverLevel);
            return;
        }
        if (++age > maximumLifetime) {
            landAtGround(serverLevel);
            return;
        }

        emitTrail(serverLevel);
        switch (constructMode()) {
            case PHASE_STAGGER -> tickStagger(serverLevel);
            case PHASE_LEAP -> tickLeap(serverLevel, owner);
            case PHASE_AIR_RUN -> tickAirRun(serverLevel);
            case PHASE_DIVE -> tickDive(serverLevel);
            default -> dismiss(serverLevel);
        }
    }

    private void tickStagger(ServerLevel level) {
        setPos(launchOrigin.x, launchOrigin.y, launchOrigin.z);
        setConstructProgress(spawnDelay == 0 ? 1.0F : Mth.clamp((float) phaseTicks / (float) spawnDelay, 0.0F, 1.0F));
        if (++phaseTicks >= spawnDelay) {
            phaseTicks = 0;
            setConstructMode(PHASE_LEAP);
            level.playSound(null, blockPosition(), TenShadowsSounds.SHADOW_LAUNCH.get(), SoundSource.HOSTILE,
                    1.0F, 0.92F + random.nextFloat() * 0.16F);
            level.playSound(null, blockPosition(), SoundEvents.WOLF_AMBIENT, SoundSource.HOSTILE, 1.25F,
                    0.82F + random.nextFloat() * 0.16F);
        }
    }

    private void tickLeap(ServerLevel level, LivingEntity owner) {
        int style = barrageStyle();
        int leapDuration = 9 + style * 2;
        float progress = Mth.clamp((float) ++phaseTicks / (float) leapDuration, 0.0F, 1.0F);
        Vec3 forward = TenShadowsData.horizontalLook(owner);
        Vec3 side = new Vec3(-forward.z, 0.0D, forward.x);
        double sideArc = style == 0 ? -1.9D : style == 2 ? 2.35D : 0.0D;
        double leapForward = style == 0 ? 2.8D : style == 1 ? 4.0D : 3.45D;
        double leapHeight = style == 0 ? 4.4D : style == 1 ? 5.35D : 6.1D;
        Vec3 end = launchOrigin.add(forward.scale(leapForward)).add(side.scale(sideArc))
                .add(0.0D, leapHeight, 0.0D);
        double eased = progress * progress * (3.0D - 2.0D * progress);
        double kick = Math.sin(progress * Math.PI) * (style == 1 ? 1.2D : 0.85D);
        Vec3 next = launchOrigin.lerp(end, eased).add(0.0D, kick, 0.0D);
        if (moveOrImpact(level, next)) {
            return;
        }
        setConstructProgress(progress);
        if (phaseTicks >= leapDuration) {
            phaseTicks = 0;
            setConstructMode(PHASE_AIR_RUN);
        }
    }

    private void tickAirRun(ServerLevel level) {
        LivingEntity target = validTrackedTarget();
        if (target != null) {
            aimPoint = target.position().add(0.0D, target.getBbHeight() * 0.45D, 0.0D);
        }
        int style = barrageStyle();
        float airProgress = Mth.clamp((float) phaseTicks / 18.0F, 0.0F, 1.0F);
        Vec3 forward = diveHeading();
        Vec3 side = new Vec3(-forward.z, 0.0D, forward.x);
        double lateral = (style - 1) * (3.2D * (1.0D - airProgress));
        double phase = phaseTicks + style * 2.35D;
        double weave;
        double altitude;
        double speedScale;
        if (style == 0) {
            // Low, hard zig-zag air steps.
            weave = Math.sin(phase * 0.88D) * 1.05D;
            altitude = 3.75D + Math.abs(Math.sin(phase * 0.72D)) * 0.78D;
            speedScale = 0.86D + Math.abs(Math.cos(phase * 0.72D)) * 0.16D;
        } else if (style == 1) {
            // A high corkscrew path with a slower, predatory cadence.
            weave = Math.sin(phase * 0.43D) * 0.78D;
            altitude = 5.75D + Math.cos(phase * 0.43D) * 0.92D;
            speedScale = 0.92D;
        } else {
            // A long accelerating bound that crosses the target's line before the dive.
            weave = Math.sin(phase * 0.61D) * 1.35D;
            altitude = 4.65D + Math.sin(phase * 0.31D) * 0.62D;
            speedScale = 1.08D + airProgress * 0.18D;
        }
        Vec3 approach = aimPoint.add(side.scale(lateral + weave)).add(0.0D, altitude, 0.0D);
        Vec3 delta = approach.subtract(position());
        Vec3 step = delta.lengthSqr() < 1.0E-6D ? Vec3.ZERO
                : delta.normalize().scale(Math.min(speed * speedScale, delta.length()));
        damageAlong(level, getBoundingBox().expandTowards(step).inflate(0.65D));
        if (moveOrImpact(level, position().add(step))) {
            return;
        }
        setConstructProgress(Mth.clamp((float) ++phaseTicks / 18.0F, 0.0F, 1.0F));
        if (phaseTicks >= 18 || delta.lengthSqr() <= 36.0D) {
            Vec3 divePoint = aimPoint;
            target = validTrackedTarget();
            if (target != null) {
                divePoint = target.position().add(0.0D, Math.min(0.8D, target.getBbHeight() * 0.3D), 0.0D);
            }
            Vec3 diveForward = diveHeading();
            Vec3 diveSide = new Vec3(-diveForward.z, 0.0D, diveForward.x);
            if (style == 0) {
                divePoint = divePoint.add(diveSide.scale(0.55D)).add(0.0D, 0.2D, 0.0D);
            } else if (style == 2) {
                divePoint = divePoint.subtract(diveSide.scale(1.35D)).add(0.0D, -0.15D, 0.0D);
            }
            Vec3 direction = divePoint.subtract(position());
            if (direction.lengthSqr() < 1.0E-6D) {
                direction = new Vec3(0.0D, -1.0D, 0.0D);
            }
            double diveScale = style == 0 ? 1.28D : style == 1 ? 1.48D : 1.38D;
            diveVelocity = direction.normalize().scale(speed * diveScale);
            double minimumDrop = style == 1 ? -0.34D : -0.18D;
            if (diveVelocity.y > minimumDrop) {
                diveVelocity = new Vec3(diveVelocity.x, minimumDrop, diveVelocity.z)
                        .normalize().scale(speed * diveScale);
            }
            phaseTicks = 0;
            setConstructMode(PHASE_DIVE);
        }
    }

    private Vec3 diveHeading() {
        Vec3 horizontal = new Vec3(aimPoint.x - getX(), 0.0D, aimPoint.z - getZ());
        if (horizontal.lengthSqr() < 1.0E-6D) {
            double yaw = Math.toRadians(getYRot());
            horizontal = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        return horizontal.normalize();
    }

    @Nullable
    private LivingEntity validTrackedTarget() {
        LivingEntity target = targetEntity();
        LivingEntity owner = owner();
        if (target == null || owner == null || !target.isAlive() || target.level() != level()
                || !TenShadowsData.isHostile(owner, target)) {
            if (target != null) {
                setTargetEntity(null);
            }
            return null;
        }
        return target;
    }

    private void tickDive(ServerLevel level) {
        int style = barrageStyle();
        LivingEntity target = validTrackedTarget();
        if (target != null) {
            Vec3 targetPoint = target.position().add(0.0D, Math.min(0.9D, target.getBbHeight() * 0.4D), 0.0D);
            Vec3 correction = targetPoint.subtract(position());
            if (correction.lengthSqr() > 1.0E-6D) {
                double baseSpeed = speed * (style == 0 ? 1.28D : style == 1 ? 1.48D : 1.38D);
                Vec3 desired = correction.normalize().scale(baseSpeed);
                // Keep each launch readable while still following a moving RED lock accurately.
                diveVelocity = diveVelocity.lerp(desired, 0.24D);
                if (diveVelocity.lengthSqr() > 1.0E-6D) {
                    diveVelocity = diveVelocity.normalize().scale(baseSpeed);
                }
            }
        }
        double acceleration = 1.0D + Math.min(style == 2 ? 0.34D : 0.2D, phaseTicks * 0.018D);
        Vec3 step = diveVelocity.scale(acceleration);
        if (style == 0) {
            Vec3 horizontal = new Vec3(step.x, 0.0D, step.z);
            if (horizontal.lengthSqr() > 1.0E-6D) {
                Vec3 side = new Vec3(-horizontal.z, 0.0D, horizontal.x).normalize();
                step = step.add(side.scale(Math.sin((phaseTicks + 1) * 0.72D) * 0.14D));
            }
        }
        AABB swept = getBoundingBox().expandTowards(step).inflate(0.8D);
        damageAlong(level, swept);
        if (moveOrImpact(level, position().add(step))) {
            return;
        }
        phaseTicks++;
        setConstructProgress(Mth.clamp((float) phaseTicks / 28.0F, 0.0F, 1.0F));
        int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Mth.floor(getX()), Mth.floor(getZ()));
        if (getY() <= groundY + 0.12D) {
            impact(level, new Vec3(getX(), groundY + 0.02D, getZ()));
        }
    }

    private void damageAlong(ServerLevel level, AABB swept) {
        LivingEntity owner = owner();
        if (owner == null) {
            return;
        }
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, swept,
                candidate -> TenShadowsData.canDamage(owner, candidate)
                        && !piercedTargets.contains(candidate.getUUID()))) {
            // One dog may pierce several entities, but never repeatedly farms the same target.
            piercedTargets.add(target.getUUID());
            if (TenShadowsDamage.applyFinalCurseHit(level, this, target, damage, 0.55D, true)) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                        target.getZ(), 18, 0.7D, 0.7D, 0.7D, 0.06D);
                level.playSound(null, target.blockPosition(), TenShadowsSounds.SHADOW_IMPACT.get(),
                        SoundSource.HOSTILE, 1.15F, 0.86F + random.nextFloat() * 0.12F);
                level.playSound(null, target.blockPosition(), SoundEvents.WOLF_GROWL, SoundSource.HOSTILE,
                        1.35F, 0.72F + random.nextFloat() * 0.14F);
            }
        }
    }

    private void moveConstructTo(Vec3 next) {
        Vec3 movement = next.subtract(position());
        if (movement.lengthSqr() > 1.0E-6D) {
            double horizontal = Math.sqrt(movement.x * movement.x + movement.z * movement.z);
            setYRot((float) (Mth.atan2(movement.z, movement.x) * Mth.RAD_TO_DEG) - 90.0F);
            setYBodyRot(getYRot());
            setXRot((float) (-(Mth.atan2(movement.y, horizontal) * Mth.RAD_TO_DEG)));
        }
        setPos(next.x, next.y, next.z);
    }

    private boolean moveOrImpact(ServerLevel level, Vec3 next) {
        if (launchOrigin.distanceToSqr(next) > maximumTravelDistance * maximumTravelDistance) {
            landAtGround(level);
            return true;
        }
        Vec3 from = position().add(0.0D, getBbHeight() * 0.5D, 0.0D);
        Vec3 to = next.add(0.0D, getBbHeight() * 0.5D, 0.0D);
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        Vec3 movement = next.subtract(position());
        if (hit.getType() == HitResult.Type.BLOCK
                || !level.noCollision(this, getBoundingBox().move(movement))) {
            Vec3 location = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : next;
            int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    Mth.floor(location.x), Mth.floor(location.z));
            impact(level, new Vec3(location.x, groundY + 0.02D, location.z));
            return true;
        }
        moveConstructTo(next);
        return false;
    }

    private static Vec3 clampAimToFirstBlock(ServerLevel level, LivingEntity owner, Vec3 fallbackAim) {
        Vec3 start = owner.getEyePosition();
        Vec3 requested = fallbackAim == null ? start.add(owner.getLookAngle().normalize().scale(100.0D))
                : fallbackAim;
        BlockHitResult hit = level.clip(new ClipContext(start, requested, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return requested;
        }
        Vec3 direction = requested.subtract(start);
        return direction.lengthSqr() < 1.0E-6D ? hit.getLocation()
                : hit.getLocation().subtract(direction.normalize().scale(0.2D));
    }

    private static void playOriginalHowl(ServerLevel level, Vec3 position, float volume, float pitch) {
        var howl = ForgeRegistries.SOUND_EVENTS.getValue(new net.minecraft.resources.ResourceLocation(
                "entity.wolf.howl"));
        level.playSound(null, BlockPos.containing(position), howl == null ? SoundEvents.WOLF_AMBIENT : howl,
                SoundSource.NEUTRAL, volume, pitch);
    }

    private void landAtGround(ServerLevel level) {
        int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Mth.floor(getX()), Mth.floor(getZ()));
        impact(level, new Vec3(getX(), groundY + 0.02D, getZ()));
    }

    private void impact(ServerLevel level, Vec3 position) {
        LivingEntity owner = owner();
        if (owner != null) {
            ShadowZoneEntity.spawn(level, owner, position, zoneRadius, zoneLifetime);
        }
        level.sendParticles(ParticleTypes.LARGE_SMOKE, position.x, position.y + 0.3D, position.z,
                45, 1.6D, 0.55D, 1.6D, 0.055D);
        level.sendParticles(ParticleTypes.ASH, position.x, position.y + 0.2D, position.z,
                32, 1.4D, 0.25D, 1.4D, 0.02D);
        level.playSound(null, BlockPos.containing(position), SoundEvents.GENERIC_EXTINGUISH_FIRE,
                SoundSource.HOSTILE, 1.2F, 0.55F);
        discard();
    }

    private void dismiss(ServerLevel level) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + getBbHeight() * 0.45D, getZ(),
                28, 0.85D, 0.65D, 0.85D, 0.035D);
        level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.35D, getZ(),
                18, 0.7D, 0.45D, 0.7D, 0.055D);
        level.playSound(null, blockPosition(), SoundEvents.GENERIC_EXTINGUISH_FIRE,
                SoundSource.HOSTILE, 1.0F, 0.58F);
        discard();
    }

    private void emitTrail(ServerLevel level) {
        int count = constructMode() == PHASE_DIVE ? 13 : 8;
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + getBbHeight() * 0.45D, getZ(),
                count, 0.58D, 0.45D, 0.58D, 0.025D);
        if ((tickCount & 1) == 0) {
            Vec3 heading = diveHeading();
            Vec3 side = new Vec3(-heading.z, 0.0D, heading.x).scale((barrageStyle() - 1) * 0.32D);
            level.sendParticles(ParticleTypes.SQUID_INK, getX() + side.x, getY() + 0.58D,
                    getZ() + side.z, 2, 0.28D, 0.3D, 0.28D, 0.015D);
        }
        if ((tickCount & 1) == 0) {
            level.sendParticles(ParticleTypes.ASH, getX(), getY() + 0.3D, getZ(), 3,
                    0.5D, 0.25D, 0.5D, 0.01D);
        }
        emitIncompleteSmoke(level);
        if (constructMode() == PHASE_AIR_RUN && (tickCount + barrageStyle()) % 4 == 0) {
            double spread = barrageStyle() == 1 ? 0.62D : barrageStyle() == 2 ? 0.42D : 0.5D;
            level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() - 0.05D, getZ(),
                    barrageStyle() == 1 ? 10 : 7, spread, 0.08D, spread, 0.025D);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() - 0.12D, getZ(),
                    5, spread * 0.66D, 0.04D, spread * 0.66D, 0.012D);
            level.playSound(null, blockPosition(), SoundEvents.WOOL_STEP, SoundSource.HOSTILE,
                    0.38F, 0.62F + barrageStyle() * 0.1F);
        }
    }

    private void emitIncompleteSmoke(ServerLevel level) {
        double yaw = getYRot() * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin((float) yaw), 0.0D, Mth.cos((float) yaw));
        Vec3 side = new Vec3(-forward.z, 0.0D, forward.x);
        Vec3 center = position().add(0.0D, 0.48D, 0.0D);
        Vec3[] gaps;
        if (barrageStyle() == 0) {
            gaps = new Vec3[] {
                    center.subtract(forward.scale(0.15D)).add(0.0D, 0.06D, 0.0D),
                    center.subtract(forward.scale(0.92D)).add(side.scale(0.2D)).add(0.0D, 0.1D, 0.0D)
            };
        } else if (barrageStyle() == 1) {
            gaps = new Vec3[] {
                    center.subtract(forward.scale(0.08D)).add(0.0D, 0.08D, 0.0D),
                    center.subtract(forward.scale(0.75D)).subtract(side.scale(0.35D)).add(0.0D, -0.08D, 0.0D)
            };
        } else {
            gaps = new Vec3[] {
                    center.subtract(forward.scale(0.18D)).add(0.0D, 0.04D, 0.0D),
                    center.subtract(forward.scale(0.82D)).add(side.scale(0.42D)).add(0.0D, -0.08D, 0.0D)
            };
        }
        for (Vec3 gap : gaps) {
            level.sendParticles(ParticleTypes.SQUID_INK, gap.x, gap.y, gap.z,
                    constructMode() == PHASE_DIVE ? 11 : 7, 0.3D, 0.25D, 0.3D, 0.018D);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, gap.x, gap.y, gap.z,
                    constructMode() == PHASE_DIVE ? 13 : 9, 0.36D, 0.3D, 0.36D, 0.026D);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, gap.x, gap.y, gap.z,
                    constructMode() == PHASE_DIVE ? 4 : 2, 0.18D, 0.16D, 0.18D, 0.008D);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        putVec(tag, "TsHoundLaunch", launchOrigin);
        putVec(tag, "TsHoundAim", aimPoint);
        putVec(tag, "TsHoundDive", diveVelocity);
        tag.putDouble("TsHoundDamage", damage);
        tag.putDouble("TsHoundSpeed", speed);
        tag.putDouble("TsHoundZoneRadius", zoneRadius);
        tag.putInt("TsHoundZoneLifetime", zoneLifetime);
        tag.putInt("TsHoundLifetime", maximumLifetime);
        tag.putInt("TsHoundDelay", spawnDelay);
        tag.putInt("TsHoundPhaseTicks", phaseTicks);
        tag.putInt("TsHoundAge", age);
        tag.putInt("TsHoundStyle", barrageStyle());
        tag.putDouble("TsHoundMaxTravel", maximumTravelDistance);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        launchOrigin = getVec(tag, "TsHoundLaunch");
        aimPoint = getVec(tag, "TsHoundAim");
        diveVelocity = getVec(tag, "TsHoundDive");
        damage = Math.max(0.0D, tag.getDouble("TsHoundDamage"));
        speed = Math.max(0.2D, tag.getDouble("TsHoundSpeed"));
        zoneRadius = Math.max(0.5D, tag.getDouble("TsHoundZoneRadius"));
        zoneLifetime = Math.max(1, tag.getInt("TsHoundZoneLifetime"));
        maximumLifetime = Math.max(30, tag.getInt("TsHoundLifetime"));
        spawnDelay = Math.max(0, tag.getInt("TsHoundDelay"));
        phaseTicks = Math.max(0, tag.getInt("TsHoundPhaseTicks"));
        age = Math.max(0, tag.getInt("TsHoundAge"));
        maximumTravelDistance = tag.contains("TsHoundMaxTravel")
                ? Math.max(12.0D, tag.getDouble("TsHoundMaxTravel")) : 100.0D;
        setBarrageStyle(tag.getInt("TsHoundStyle"));
    }

    private static void putVec(CompoundTag tag, String key, Vec3 value) {
        tag.putDouble(key + "X", value.x);
        tag.putDouble(key + "Y", value.y);
        tag.putDouble(key + "Z", value.z);
    }

    private static Vec3 getVec(CompoundTag tag, String key) {
        return new Vec3(tag.getDouble(key + "X"), tag.getDouble(key + "Y"), tag.getDouble(key + "Z"));
    }
}
