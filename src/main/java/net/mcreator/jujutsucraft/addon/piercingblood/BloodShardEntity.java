package net.mcreator.jujutsucraft.addon.piercingblood;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.mcreator.jujutsucraft.addon.combat.GuardSystem;
import net.mcreator.jujutsucraft.addon.limb.LimbEntityRegistry;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.AntiInfinityProcedure;
import net.mcreator.jujutsucraft.procedures.BlockDestroyAllDirectionProcedure;
import net.mcreator.jujutsucraft.procedures.BulletDomainHit2Procedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.LogicBetrayalProcedure;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/**
 * Addon-side homing projectile used by the crouch Piercing Blood burst.
 *
 * <p>The gameplay contract is a real projectile entity rather than an orbiting fake particle: it
 * launches fast, slows into homing flight, searches for valid JJC targets, deals RangeAttack
 * damage on contact, can break weak blocks, and despawns after its lifetime expires.</p>
 */
public class BloodShardEntity extends Entity {

    private static final EntityDataAccessor<Float> ORIGIN_X = SynchedEntityData.defineId(BloodShardEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ORIGIN_Y = SynchedEntityData.defineId(BloodShardEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ORIGIN_Z = SynchedEntityData.defineId(BloodShardEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(BloodShardEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> OWNER_ID = SynchedEntityData.defineId(BloodShardEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> TARGET = SynchedEntityData.defineId(BloodShardEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> YAW = SynchedEntityData.defineId(BloodShardEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PITCH = SynchedEntityData.defineId(BloodShardEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(BloodShardEntity.class, EntityDataSerializers.FLOAT);

    private static final int DEFAULT_LIFETIME = 210;
    private static final float MAX_HEALTH = 12.0F;
    private static final int HURT_COOLDOWN_TICKS = 3;
    private static final int NPC_COUNTER_COOLDOWN_TICKS = 8;
    private static final double NPC_COUNTER_RANGE = 7.0D;
    private static final double BASE_DAMAGE = 5.5D;
    private static final double DEFAULT_ACQUIRE_RADIUS = 46.0D;
    private static final double DAMAGE_QUERY_RADIUS = 1.65D;
    private static final double POWER_PER_CHARGE = 0.085D;
    private static final double SWEEP_STEP = 0.18D;
    private static final double SPAWN_SPREAD = 0.30D;
    private static final double SPAWN_OFFSET = 0.38D;
    private static final int REACQUIRE_INTERVAL_TICKS = 4;
    private static final double TARGET_HEIGHT_FACTOR = 0.58D;
    private int lifetime;
    private double chargePower;
    private int maxLifetime = DEFAULT_LIFETIME;
    private int targetCap = 2;
    private int hurtCooldown;
    private int npcCounterCooldown;
    private int reacquireCooldown;
    private boolean npcCounterEnabled = true;
    private int npcCounterChancePercent = 12;
    private UUID ownerUuid;
    private boolean debugStill;
    private boolean applyingCollisionDamage;
    private Vec3 heading = new Vec3(0.0D, 0.0D, 1.0D);
    private Vec3 steeringMemory = Vec3.ZERO;

    public BloodShardEntity(EntityType<? extends BloodShardEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(ORIGIN_X, 0.0F);
        this.entityData.define(ORIGIN_Y, 0.0F);
        this.entityData.define(ORIGIN_Z, 0.0F);
        this.entityData.define(RADIUS, 0.0F);
        this.entityData.define(OWNER_ID, 0);
        this.entityData.define(TARGET, Optional.empty());
        this.entityData.define(YAW, 0);
        this.entityData.define(PITCH, 0);
        this.entityData.define(HEALTH, MAX_HEALTH);
    }

    public Vec3 origin() {
        return new Vec3(this.entityData.get(ORIGIN_X), this.entityData.get(ORIGIN_Y), this.entityData.get(ORIGIN_Z));
    }

    public double radius() {
        return this.entityData.get(RADIUS);
    }

    public int ownerId() {
        return this.entityData.get(OWNER_ID);
    }

    public Optional<UUID> targetUUID() {
        return this.entityData.get(TARGET);
    }

    public int projectileYaw() {
        return this.entityData.get(YAW);
    }

    public int projectilePitch() {
        return this.entityData.get(PITCH);
    }

    public float shardHealth() {
        return this.entityData.get(HEALTH);
    }

    @Override
    public void tick() {
        super.tick();
        this.setNoGravity(true);

        if (this.level().isClientSide) {
            return;
        }

        if (this.hurtCooldown > 0) {
            this.hurtCooldown--;
        }

        if (this.debugStill) {
            this.setDeltaMovement(Vec3.ZERO);
            this.lifetime++;
            if (this.lifetime >= this.maxLifetime) {
                this.discard();
            }
            return;
        }

        int previousLifetime = this.lifetime;
        double power = this.damagePower();
        Entity target = this.resolveTarget();
        if (this.reacquireCooldown > 0) {
            this.reacquireCooldown--;
        }
        if (target == null && this.reacquireCooldown <= 0) {
            this.acquireTarget();
            target = this.resolveTarget();
        }

        ShardGuidance.Step guidance;
        if (target != null) {
            this.tryTargetCounterAttack(target, power);
            if (this.isRemoved()) {
                return;
            }
            Vec3 targetCenter = target.position().add(0.0D, target.getBbHeight() * TARGET_HEIGHT_FACTOR, 0.0D);
            guidance = ShardGuidance.pursue(this.currentHeading(), this.steeringMemory, this.position(),
                    targetCenter, target.getDeltaMovement(), previousLifetime, this.chargePower);
        } else {
            guidance = ShardGuidance.loiter(this.currentHeading(), this.steeringMemory, this.position(),
                    this.origin(), Math.max(4.0D, this.radius()), previousLifetime, this.getId());
        }
        this.heading = guidance.heading();
        this.steeringMemory = guidance.steeringMemory();
        this.setRotationFromDirection(this.heading);
        this.applyVelocity(this.heading, guidance.speed());

        BulletDomainHit2Procedure.execute(this.level(), this);

        Vec3 previousPos = this.position();
        Vec3 velocity = this.getDeltaMovement();
        Vec3 nextPos = previousPos.add(velocity);
        CollisionResult collision = this.sweepMovement(previousPos, nextPos, velocity, power);
        if (collision.entityHit) {
            this.clearTarget();
        }

        Vec3 moveVelocity = this.getDeltaMovement();
        Vec3 trailStart = previousPos.distanceToSqr(this.position()) > 16.0D
                ? this.position().subtract(moveVelocity)
                : previousPos;
        this.move(MoverType.SELF, moveVelocity);
        this.renderShardTrail(trailStart, this.position(), moveVelocity);

        if ((target == null || collision.entityHit) && this.reacquireCooldown <= 0) {
            this.acquireTarget();
        }

        this.lifetime = previousLifetime + 1;

        if (this.lifetime >= this.maxLifetime) {
            this.discard();
        }
    }

    private double damagePower() {
        return 1.0D + POWER_PER_CHARGE * Math.max(0.0D, this.chargePower);
    }

    private void applyVelocity(Vec3 direction, double speed) {
        Vec3 safe = direction.lengthSqr() > 1.0E-8D ? direction.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        this.setDeltaMovement(safe.scale(speed));
    }

    private Vec3 currentHeading() {
        if (this.heading != null && this.heading.lengthSqr() > 1.0E-8D) {
            return this.heading.normalize();
        }
        Vec3 velocity = this.getDeltaMovement();
        if (velocity.lengthSqr() > 1.0E-8D) {
            this.heading = velocity.normalize();
            return this.heading;
        }
        this.heading = this.directionFromRotation();
        return this.heading;
    }

    private void setHeading(Vec3 direction) {
        this.heading = ShardGuidance.safeDirection(direction);
        this.setRotationFromDirection(this.heading);
    }

    private Vec3 directionFromRotation() {
        double yaw = Math.toRadians(this.entityData.get(YAW));
        double pitch = Math.toRadians(this.entityData.get(PITCH));
        double cosPitch = Math.cos(pitch);
        return new Vec3(-Math.sin(yaw) * cosPitch, -Math.sin(pitch), Math.cos(yaw) * cosPitch);
    }

    private void setRotationFromDirection(Vec3 direction) {
        Vec3 safe = direction.lengthSqr() > 1.0E-8D ? direction.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        double yaw = Math.atan2(safe.z, safe.x) * (180.0D / Math.PI) - 90.0D;
        double horizontal = Math.sqrt(safe.x * safe.x + safe.z * safe.z);
        double pitch = -Math.atan2(safe.y, horizontal) * (180.0D / Math.PI);
        this.entityData.set(YAW, (int) Mth.wrapDegrees((float) yaw));
        this.entityData.set(PITCH, (int) Mth.wrapDegrees((float) pitch));
        this.setYRot((float) this.entityData.get(YAW));
        this.setXRot((float) this.entityData.get(PITCH));
    }

    private CollisionResult sweepMovement(Vec3 from, Vec3 to, Vec3 velocity, double power) {
        if (from == null || to == null) {
            return CollisionResult.NONE;
        }

        Vec3 delta = to.subtract(from);
        double distance = delta.length();
        Vec3 direction = distance > 1.0E-8D ? delta.scale(1.0D / distance) : this.currentHeading();
        int steps = Math.max(1, (int) Math.ceil(distance / SWEEP_STEP));
        boolean blockHit = false;
        boolean entityHit = false;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            Vec3 point = from.add(delta.scale(t));
            if (!blockHit && this.handleBlockCollision(point, direction, power)) {
                blockHit = true;
            }
            if (!entityHit && this.handleEntityCollision(point, velocity, power)) {
                entityHit = true;
            }
            if (blockHit && entityHit) {
                break;
            }
        }
        return new CollisionResult(blockHit, entityHit);
    }

    private boolean handleBlockCollision(Vec3 point, Vec3 direction, double power) {
        if (point == null) {
            return false;
        }

        BlockPos hitPos = BlockPos.containing(point.x, point.y, point.z);
        if (!isCollisionBlock(hitPos)) {
            return false;
        }

        if (this.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            BlockState state = this.level().getBlockState(hitPos);
            float hardness = state.getDestroySpeed(this.level(), hitPos);
            if (hardness >= 0.0F && hardness < 100.0F) {
                this.level().destroyBlock(hitPos, false);
            }
        }

        CompoundTag data = this.getPersistentData();
        data.putDouble("BlockDamage", power);
        data.putDouble("BlockRange", 1.0D);
        BlockDestroyAllDirectionProcedure.execute(this.level(), point.x, point.y, point.z, this);
        if (this.level() instanceof ServerLevel serverLevel) {
            VfxSystem.get().blockImpact(serverLevel, point, direction);
        }
        return true;
    }

    private boolean handleEntityCollision(Vec3 point, Vec3 velocity, double power) {
        if (point == null) {
            return false;
        }

        List<Entity> hits = this.level().getEntitiesOfClass(Entity.class,
                new AABB(point, point).inflate(1.0D),
                candidate -> candidate != null && candidate != this && this.isValidTarget(candidate));
        if (hits.isEmpty()) {
            return false;
        }

        for (Entity hit : hits) {
            if (hit instanceof LivingEntity victim && GuardSystem.tryDeflectIncomingSkill(victim, this)) {
                return true;
            }
        }

        Entity source = this.attackSource();
        for (Entity hit : hits) {
            if (hit instanceof LivingEntity victim && this.isBlockedByInfinity(victim, source)) {
                SoundRouter.shardHit(this);
                if (this.level() instanceof ServerLevel serverLevel) {
                    VfxSystem.get().entityImpact(serverLevel, point, velocity);
                }
                return true;
            }
        }

        CompoundTag data = source.getPersistentData();
        data.putDouble("Damage", BASE_DAMAGE * power);
        data.putDouble("Range", DAMAGE_QUERY_RADIUS);
        data.putDouble("knockback", 0.1D);
        data.putDouble("effect", 11.0D);
        data.putDouble("projectile_type", 1.0D);
        this.applyingCollisionDamage = true;
        try {
            RangeAttackProcedure.execute(this.level(), point.x, point.y, point.z, source);
        } finally {
            this.applyingCollisionDamage = false;
        }

        SoundRouter.shardHit(this);
        if (this.level() instanceof ServerLevel serverLevel) {
            VfxSystem.get().entityImpact(serverLevel, point, velocity);
        }
        return true;
    }

    private boolean isBlockedByInfinity(LivingEntity victim, Entity source) {
        if (victim == null || source == null || victim == source) {
            return false;
        }
        boolean infinity = victim.hasEffect((MobEffect) JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                || victim.getPersistentData().getBoolean("infinity")
                || victim.getPersistentData().getBoolean("Infinity");
        return infinity && !AntiInfinityProcedure.execute(source);
    }

    private boolean isCollisionBlock(BlockPos pos) {
        if (pos == null || this.level().isEmptyBlock(pos)) {
            return false;
        }
        return !this.level().getBlockState(pos).getCollisionShape(this.level(), pos).isEmpty();
    }

    private boolean isValidTarget(Entity candidate) {
        if (!(candidate instanceof LivingEntity living) || !living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (this.ownerUuid != null && candidate.getUUID().equals(this.ownerUuid)) {
            return false;
        }
        if (GuardSystem.isDeflectSafeHit(this, candidate)) {
            return false;
        }
        Entity source = this.attackSource();
        if (source != this && candidate == source) {
            return false;
        }
        return LogicAttackProcedure.execute(this.level(), source, candidate)
                && !LogicBetrayalProcedure.execute(this.level(), source, candidate);
    }

    private Entity attackSource() {
        Entity owner = this.resolveOwnerEntity();
        if (owner instanceof LivingEntity living && living.isAlive()) {
            return owner;
        }
        return this;
    }

    private Entity resolveOwnerEntity() {
        if (this.level() instanceof ServerLevel serverLevel && this.ownerUuid != null) {
            Entity owner = serverLevel.getEntity(this.ownerUuid);
            if (owner != null) {
                return owner;
            }
        }
        int id = this.ownerId();
        return id != 0 ? this.level().getEntity(id) : null;
    }

    private Entity resolveTarget() {
        Optional<UUID> targetId = this.entityData.get(TARGET);
        if (targetId.isEmpty() || !(this.level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        Entity target = serverLevel.getEntity(targetId.get());
        if (target instanceof LivingEntity living && living.isAlive() && this.isValidTarget(living)) {
            return target;
        }
        this.clearTarget();
        return null;
    }

    private void acquireTarget() {
        double searchRange = this.radius() > 0.0D
                ? this.radius()
                : DEFAULT_ACQUIRE_RADIUS * (1.0D + 0.06D * Math.max(0.0D, this.chargePower));
        List<Entity> candidates = this.level().getEntitiesOfClass(Entity.class,
                new AABB(this.position(), this.position()).inflate(searchRange),
                candidate -> candidate != null && candidate != this
                        && this.isValidTarget(candidate)
                        && this.trackedShardCount(candidate) < this.targetCap);
        if (candidates.isEmpty()) {
            this.clearTarget();
            this.reacquireCooldown = REACQUIRE_INTERVAL_TICKS;
            return;
        }

        Vec3 forward = this.currentHeading();
        Entity best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (Entity candidate : candidates) {
            Vec3 toCandidate = candidate.position()
                    .add(0.0D, candidate.getBbHeight() * TARGET_HEIGHT_FACTOR, 0.0D)
                    .subtract(this.position());
            double distance = toCandidate.length();
            Vec3 direction = distance > 1.0E-8D ? toCandidate.scale(1.0D / distance) : forward;
            double anglePenalty = (1.0D - Mth.clamp(forward.dot(direction), -1.0D, 1.0D)) * 0.65D;
            double assignmentPenalty = this.trackedShardCount(candidate) * 0.80D;
            double score = distance / Math.max(1.0D, searchRange) + anglePenalty + assignmentPenalty;
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        if (best != null) {
            this.entityData.set(TARGET, Optional.of(best.getUUID()));
        }
        this.reacquireCooldown = REACQUIRE_INTERVAL_TICKS;
    }

    private void clearTarget() {
        this.entityData.set(TARGET, Optional.empty());
    }

    private int trackedShardCount(Entity candidate) {
        if (candidate == null || this.level() == null) {
            return 0;
        }
        UUID targetUuid = candidate.getUUID();
        double searchRange = Math.max(8.0D, this.radius() > 0.0D ? this.radius() : DEFAULT_ACQUIRE_RADIUS);
        List<BloodShardEntity> shards = this.level().getEntitiesOfClass(BloodShardEntity.class,
                new AABB(candidate.position(), candidate.position()).inflate(searchRange),
                shard -> shard != null && shard != this && sameOwner(shard)
                        && shard.targetUUID().isPresent()
                        && shard.targetUUID().get().equals(targetUuid));
        return shards.size();
    }

    private void tryTargetCounterAttack(Entity target, double power) {
        if (!this.npcCounterEnabled || this.npcCounterChancePercent <= 0 || this.npcCounterCooldown > 0) {
            if (this.npcCounterCooldown > 0) {
                this.npcCounterCooldown--;
            }
            return;
        }
        if (!(target instanceof Mob mob) || target == this.resolveOwnerEntity() || !mob.isAlive()) {
            return;
        }
        if (this.distanceToSqr(mob) > NPC_COUNTER_RANGE * NPC_COUNTER_RANGE || !mob.hasLineOfSight(this)) {
            return;
        }
        if (this.random.nextInt(100) >= this.npcCounterChancePercent) {
            return;
        }

        double attackDamage = 4.0D;
        if (mob.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
            attackDamage = Math.max(attackDamage, mob.getAttributeValue(Attributes.ATTACK_DAMAGE));
        }
        float damage = (float) Math.max(2.0D, attackDamage * Math.max(0.5D, Math.min(1.5D, power)));
        this.npcCounterCooldown = NPC_COUNTER_COOLDOWN_TICKS;
        this.hurt(mob.damageSources().mobAttack(mob), damage);
        mob.getLookControl().setLookAt(this, 30.0F, 30.0F);
        mob.swing(InteractionHand.MAIN_HAND);
    }

    private boolean sameOwner(BloodShardEntity other) {
        if (other == null) {
            return false;
        }
        if (this.ownerUuid == null || other.ownerUuid == null) {
            return this.ownerId() != 0 && this.ownerId() == other.ownerId();
        }
        return this.ownerUuid.equals(other.ownerUuid);
    }

    private void renderShardTrail(Vec3 from, Vec3 to, Vec3 velocity) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        VfxSystem.get().shardTrailSegment(serverLevel, from, to, velocity);
    }

    private static final class CollisionResult {
        static final CollisionResult NONE = new CollisionResult(false, false);

        final boolean blockHit;
        final boolean entityHit;

        CollisionResult(boolean blockHit, boolean entityHit) {
            this.blockHit = blockHit;
            this.entityHit = entityHit;
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.entityData.set(ORIGIN_X, tag.getFloat("OriginX"));
        this.entityData.set(ORIGIN_Y, tag.getFloat("OriginY"));
        this.entityData.set(ORIGIN_Z, tag.getFloat("OriginZ"));
        this.entityData.set(RADIUS, tag.getFloat("Radius"));
        this.entityData.set(OWNER_ID, tag.getInt("OwnerId"));
        this.entityData.set(YAW, tag.getInt("ProjectileYaw"));
        this.entityData.set(PITCH, tag.getInt("ProjectilePitch"));
        if (tag.contains("ShardHealth")) {
            this.entityData.set(HEALTH, Mth.clamp(tag.getFloat("ShardHealth"), 0.0F, MAX_HEALTH));
        } else {
            this.entityData.set(HEALTH, MAX_HEALTH);
        }
        if (tag.hasUUID("Owner")) {
            this.ownerUuid = tag.getUUID("Owner");
        }
        if (tag.hasUUID("Target")) {
            this.entityData.set(TARGET, Optional.of(tag.getUUID("Target")));
        } else {
            this.entityData.set(TARGET, Optional.empty());
        }
        this.lifetime = tag.getInt("Lifetime");
        this.chargePower = tag.getDouble("ChargePower");
        this.maxLifetime = tag.contains("MaxLifetime") ? tag.getInt("MaxLifetime") : DEFAULT_LIFETIME;
        this.targetCap = tag.contains("TargetCap") ? Math.max(1, tag.getInt("TargetCap")) : 2;
        this.npcCounterEnabled = !tag.contains("NpcCounterEnabled") || tag.getBoolean("NpcCounterEnabled");
        this.npcCounterChancePercent = tag.contains("NpcCounterChancePercent")
                ? Mth.clamp(tag.getInt("NpcCounterChancePercent"), 0, 100)
                : 12;
        this.reacquireCooldown = Math.max(0, tag.getInt("ReacquireCooldown"));
        this.heading = readVector(tag, "Heading", this.directionFromRotation());
        this.steeringMemory = readVector(tag, "Steering", Vec3.ZERO);
        this.debugStill = tag.getBoolean("DebugStill");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("OriginX", this.entityData.get(ORIGIN_X));
        tag.putFloat("OriginY", this.entityData.get(ORIGIN_Y));
        tag.putFloat("OriginZ", this.entityData.get(ORIGIN_Z));
        tag.putFloat("Radius", this.entityData.get(RADIUS));
        tag.putInt("OwnerId", this.ownerId());
        tag.putInt("ProjectileYaw", this.entityData.get(YAW));
        tag.putInt("ProjectilePitch", this.entityData.get(PITCH));
        tag.putFloat("ShardHealth", this.entityData.get(HEALTH));
        if (this.ownerUuid != null) {
            tag.putUUID("Owner", this.ownerUuid);
        }
        this.targetUUID().ifPresent(uuid -> tag.putUUID("Target", uuid));
        tag.putInt("Lifetime", this.lifetime);
        tag.putDouble("ChargePower", this.chargePower);
        tag.putInt("MaxLifetime", this.maxLifetime);
        tag.putInt("TargetCap", this.targetCap);
        tag.putBoolean("NpcCounterEnabled", this.npcCounterEnabled);
        tag.putInt("NpcCounterChancePercent", this.npcCounterChancePercent);
        tag.putInt("ReacquireCooldown", this.reacquireCooldown);
        writeVector(tag, "Heading", this.currentHeading());
        writeVector(tag, "Steering", this.steeringMemory);
        tag.putBoolean("DebugStill", this.debugStill);
    }

    private static Vec3 readVector(CompoundTag tag, String prefix, Vec3 fallback) {
        if (tag.contains(prefix + "X") || tag.contains(prefix + "Y") || tag.contains(prefix + "Z")) {
            Vec3 value = new Vec3(tag.getDouble(prefix + "X"), tag.getDouble(prefix + "Y"),
                    tag.getDouble(prefix + "Z"));
            if (Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z)) {
                return value;
            }
        }
        return fallback;
    }

    private static void writeVector(CompoundTag tag, String prefix, Vec3 value) {
        Vec3 safe = value == null ? Vec3.ZERO : value;
        tag.putDouble(prefix + "X", safe.x);
        tag.putDouble(prefix + "Y", safe.y);
        tag.putDouble(prefix + "Z", safe.z);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide || this.isRemoved()) {
            return true;
        }
        if (this.applyingCollisionDamage || amount <= 0.0F || (source != null && this.isInvulnerableTo(source))) {
            return false;
        }
        if (this.hurtCooldown > 0) {
            return true;
        }

        float nextHealth = Math.max(0.0F, this.entityData.get(HEALTH) - amount);
        this.entityData.set(HEALTH, nextHealth);
        this.hurtCooldown = HURT_COOLDOWN_TICKS;
        this.hurtMarked = true;

        Vec3 hitDir = this.damageDirection(source);
        if (this.level() instanceof ServerLevel serverLevel) {
            VfxSystem.get().entityImpact(serverLevel, this.position(), hitDir);
        }
        SoundRouter.shardHit(this);

        if (nextHealth <= 0.0F) {
            this.discard();
        }
        return true;
    }

    private Vec3 damageDirection(DamageSource source) {
        Entity attacker = source != null ? source.getEntity() : null;
        if (attacker != null) {
            Vec3 away = this.position().subtract(attacker.position());
            if (away.lengthSqr() > 1.0E-8D) {
                return away.normalize();
            }
        }
        Vec3 velocity = this.getDeltaMovement();
        if (velocity.lengthSqr() > 1.0E-8D) {
            return velocity.reverse().normalize();
        }
        return new Vec3(0.0D, 1.0D, 0.0D);
    }

    public void redirectFlight(Vec3 velocity) {
        if (velocity == null || velocity.lengthSqr() <= 1.0E-8D) {
            return;
        }
        Vec3 direction = velocity.normalize();
        this.clearTarget();
        this.heading = direction;
        this.steeringMemory = Vec3.ZERO;
        this.setRotationFromDirection(this.heading);
        this.setDeltaMovement(velocity);
        this.hasImpulse = true;
        this.hurtMarked = true;
    }

    public static BloodShardEntity spawn(Level level, LivingEntity caster, Vec3 origin, double radius, PiercingBloodConfig cfg) {
        Vec3 dir = caster != null ? caster.getLookAngle() : new Vec3(0.0D, 0.0D, 1.0D);
        return spawnPiercingProjectile(level, caster, origin, dir, radius, cfg, 0.0D);
    }

    public static BloodShardEntity spawnPiercingProjectile(Level level, LivingEntity caster, Vec3 origin,
                                                          Vec3 direction, double searchRadius,
                                                          PiercingBloodConfig cfg) {
        return spawnPiercingProjectile(level, caster, origin, direction, searchRadius, cfg, 0.0D);
    }

    public static BloodShardEntity spawnPiercingProjectile(Level level, LivingEntity caster, Vec3 origin,
                                                          Vec3 direction, double searchRadius,
                                                          PiercingBloodConfig cfg, double chargePower) {
        if (level == null || caster == null || origin == null) {
            return null;
        }

        BloodShardEntity projectile = new BloodShardEntity(LimbEntityRegistry.BLOOD_SHARD.get(), level);
        Vec3 safeDirection = direction != null && direction.lengthSqr() > 1.0E-8D
                ? direction.normalize()
                : safeDirection(caster.getLookAngle());
        Vec3 spreadDirection = spreadDirection(safeDirection, projectile.random);
        Vec3 spawnPos = origin.add(spawnOffset(safeDirection, projectile.random));

        projectile.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, caster.getYRot(), caster.getXRot());
        projectile.entityData.set(ORIGIN_X, (float) origin.x);
        projectile.entityData.set(ORIGIN_Y, (float) origin.y);
        projectile.entityData.set(ORIGIN_Z, (float) origin.z);
        projectile.entityData.set(RADIUS, (float) Math.max(0.0D, searchRadius));
        projectile.entityData.set(OWNER_ID, caster.getId());
        projectile.ownerUuid = caster.getUUID();
        projectile.chargePower = Math.max(0.0D, Math.min(5.0D, chargePower));
        projectile.maxLifetime = cfg != null ? cfg.shardLifetimeTicks() : DEFAULT_LIFETIME;
        projectile.targetCap = cfg != null ? Math.max(1, cfg.shardsPerTargetCap()) : 2;
        projectile.npcCounterEnabled = cfg == null || cfg.shardNpcCounterEnabled();
        projectile.npcCounterChancePercent = cfg != null ? cfg.shardNpcCounterChancePercent() : 12;
        projectile.setHeading(spreadDirection);
        projectile.steeringMemory = Vec3.ZERO;
        projectile.applyVelocity(spreadDirection,
                ShardGuidance.LAUNCH_SPEED * (0.90D + projectile.random.nextDouble() * 0.20D));

        CompoundTag data = projectile.getPersistentData();
        data.putString("OWNER_UUID", caster.getStringUUID());
        data.putDouble("jjkbrp_shard_charge", projectile.chargePower);
        data.putDouble("NameRanged_ranged", 0.0D);

        level.addFreshEntity(projectile);
        SoundRouter.shardWhoosh(projectile);
        return projectile;
    }

    private static Vec3 safeDirection(Vec3 direction) {
        return direction != null && direction.lengthSqr() > 1.0E-8D
                ? direction.normalize()
                : new Vec3(0.0D, 0.0D, 1.0D);
    }

    private static Vec3 spreadDirection(Vec3 forward, RandomSource random) {
        Vec3 safeForward = safeDirection(forward);
        Vec3 right = perpendicularRight(safeForward);
        Vec3 up = right.cross(safeForward).normalize();
        double angle = random.nextDouble() * Math.PI * 2.0D;
        double amount = (0.18D + random.nextDouble() * 0.82D) * SPAWN_SPREAD;
        Vec3 offset = right.scale(Math.cos(angle) * amount).add(up.scale(Math.sin(angle) * amount * 0.75D));
        Vec3 result = safeForward.add(offset);
        return result.lengthSqr() > 1.0E-8D ? result.normalize() : safeForward;
    }

    private static Vec3 spawnOffset(Vec3 forward, RandomSource random) {
        Vec3 safeForward = safeDirection(forward);
        Vec3 right = perpendicularRight(safeForward);
        Vec3 up = right.cross(safeForward).normalize();
        double angle = random.nextDouble() * Math.PI * 2.0D;
        double amount = (0.2D + random.nextDouble() * 0.8D) * SPAWN_OFFSET;
        return right.scale(Math.cos(angle) * amount)
                .add(up.scale(Math.sin(angle) * amount))
                .add(safeForward.scale(random.nextDouble() * 0.22D));
    }

    private static Vec3 perpendicularRight(Vec3 forward) {
        Vec3 axis = Math.abs(forward.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = forward.cross(axis);
        return right.lengthSqr() > 1.0E-8D ? right.normalize() : new Vec3(1.0D, 0.0D, 0.0D);
    }

    public static BloodShardEntity spawnDebugStill(Level level, LivingEntity caster, Vec3 origin,
                                                   Vec3 direction, int lifetimeTicks) {
        if (level == null || origin == null) {
            return null;
        }

        BloodShardEntity projectile = new BloodShardEntity(LimbEntityRegistry.BLOOD_SHARD.get(), level);
        Vec3 safeDirection = direction != null && direction.lengthSqr() > 1.0E-8D
                ? direction.normalize()
                : new Vec3(0.0D, 0.0D, 1.0D);

        projectile.moveTo(origin.x, origin.y, origin.z,
                caster != null ? caster.getYRot() : 0.0F,
                caster != null ? caster.getXRot() : 0.0F);
        projectile.entityData.set(ORIGIN_X, (float) origin.x);
        projectile.entityData.set(ORIGIN_Y, (float) origin.y);
        projectile.entityData.set(ORIGIN_Z, (float) origin.z);
        projectile.entityData.set(RADIUS, 0.0F);
        projectile.entityData.set(OWNER_ID, caster != null ? caster.getId() : 0);
        projectile.ownerUuid = caster != null ? caster.getUUID() : null;
        projectile.maxLifetime = Math.max(1, lifetimeTicks);
        projectile.debugStill = true;
        projectile.setHeading(safeDirection);
        projectile.steeringMemory = Vec3.ZERO;
        projectile.setDeltaMovement(Vec3.ZERO);

        CompoundTag data = projectile.getPersistentData();
        if (caster != null) {
            data.putString("OWNER_UUID", caster.getStringUUID());
        }
        data.putDouble("jjkbrp_shard_charge", 0.0D);
        data.putDouble("NameRanged_ranged", 0.0D);

        level.addFreshEntity(projectile);
        return projectile;
    }
}
