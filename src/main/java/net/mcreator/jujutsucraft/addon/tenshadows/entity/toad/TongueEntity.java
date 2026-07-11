package net.mcreator.jujutsucraft.addon.tenshadows.entity.toad;

import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsConstructEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsEntities;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Attackable tongue hitbox joining one trap toad to the held victim. */
public class TongueEntity extends TenShadowsConstructEntity {
    public static final int MODE_TRAP = 0;
    public static final int MODE_STRIKE = 1;
    public static final String KEY_GROUP = "jjkbrp_ts_tongue_group";
    public static final String KEY_ANCHOR = "jjkbrp_ts_tongue_anchor";
    public static final String KEY_TARGET = "jjkbrp_ts_tongue_target";
    public static final String KEY_FREEZE_UNTIL = "jjkbrp_ts_tongue_freeze_until";
    public static final String KEY_FREEZE_GROUP = "jjkbrp_ts_tongue_freeze_group";

    private static final EntityDataAccessor<Optional<UUID>> ANCHOR = SynchedEntityData.defineId(
            TongueEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Optional<UUID>> GROUP = SynchedEntityData.defineId(
            TongueEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Float> END_X = SynchedEntityData.defineId(
            TongueEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> END_Y = SynchedEntityData.defineId(
            TongueEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> END_Z = SynchedEntityData.defineId(
            TongueEntity.class, EntityDataSerializers.FLOAT);
    private static final String KEY_DURATION = "TongueDuration";
    private static final String KEY_MAX_LENGTH = "TongueMaxLength";
    private static final String KEY_LOCK_X = "TongueLockX";
    private static final String KEY_LOCK_Y = "TongueLockY";
    private static final String KEY_LOCK_Z = "TongueLockZ";
    private static final String KEY_HITS_REMAINING = "TongueHitsRemaining";
    private static final double TONGUE_ROOT_FORWARD = 3.65D / 16.0D;
    private static final double TONGUE_ROOT_HEIGHT = 29.0D / 16.0D;

    private int duration = 100;
    private double maxLength = 16.0D;
    private Vec3 lockPoint = Vec3.ZERO;

    public TongueEntity(EntityType<? extends TongueEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ANCHOR, Optional.empty());
        entityData.define(GROUP, Optional.empty());
        entityData.define(END_X, 0.0F);
        entityData.define(END_Y, 0.0F);
        entityData.define(END_Z, 0.0F);
    }

    @Nullable
    public static TongueEntity spawn(ServerLevel level, LivingEntity owner, Entity anchorToad,
            LivingEntity target, float tongueHealth, int duration) {
        return spawn(level, owner, anchorToad, target, tongueHealth, duration, 16.0D);
    }

    @Nullable
    public static TongueEntity spawn(ServerLevel level, LivingEntity owner, Entity anchorToad,
            LivingEntity target, float tongueHealth, int duration, double maxLength) {
        TongueEntity tongue = TenShadowsEntities.TONGUE.get().create(level);
        if (tongue == null || !target.isAlive() || !anchorToad.isAlive()) {
            return null;
        }
        tongue.setOwner(owner);
        tongue.setAnchor(anchorToad);
        tongue.setTargetEntity(target);
        tongue.setConstructMode(MODE_TRAP);
        tongue.setGroupId(UUID.randomUUID());
        tongue.getPersistentData().putString(KEY_TARGET, target.getUUID().toString());
        tongue.duration = Math.max(0, duration);
        tongue.maxLength = Math.max(1.0D, maxLength);
        tongue.lockPoint = target.position();
        tongue.setFixedEnd(targetPoint(target, 1.0F));
        int hits = durabilityHits(tongueHealth);
        tongue.getPersistentData().putInt(KEY_HITS_REMAINING, hits);
        tongue.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hits);
        tongue.setHealth(hits);
        TenShadowsData.markOwned(tongue, owner, 6);
        tongue.updateSegment(anchorToad, targetPoint(target, 1.0F));
        if (!level.addFreshEntity(tongue)) {
            tongue.discard();
            return null;
        }
        tongue.setAnchorMouthHeld(anchorToad, true);
        level.playSound(null, anchorToad.blockPosition(), SoundEvents.FROG_TONGUE,
                SoundSource.PLAYERS, 0.9F, 0.78F + level.random.nextFloat() * 0.12F);
        return tongue;
    }

    /** Short-lived visual tongue used by ridden Attack and Barrage without freezing its target. */
    @Nullable
    public static TongueEntity spawnStrike(ServerLevel level, LivingEntity owner, Entity anchorToad,
                                           @Nullable LivingEntity target, Vec3 aimedEnd,
                                           int duration, double maxLength) {
        TongueEntity tongue = TenShadowsEntities.TONGUE.get().create(level);
        if (tongue == null || owner == null || anchorToad == null || !anchorToad.isAlive()) {
            return null;
        }
        Vec3 end = aimedEnd == null ? anchorToad.position() : aimedEnd;
        tongue.setOwner(owner);
        tongue.setAnchor(anchorToad);
        tongue.setTargetEntity(target);
        tongue.setConstructMode(MODE_STRIKE);
        // Store a mouth-relative vector so riding/turn interpolation can never pull the tongue
        // backwards through the Toad's head while it extends or retracts.
        tongue.setFixedEnd(end.subtract(mouthPoint(anchorToad, 1.0F)));
        tongue.duration = Math.max(2, duration);
        tongue.maxLength = Math.max(1.0D, maxLength);
        TenShadowsData.markOwned(tongue, owner, 6);
        tongue.updateSegment(anchorToad, tongue.strikeEnd(anchorToad, 1.0F));
        if (!level.addFreshEntity(tongue)) {
            tongue.discard();
            return null;
        }
        return tongue;
    }

    public void setAnchor(@Nullable Entity anchor) {
        entityData.set(ANCHOR, anchor == null ? Optional.empty() : Optional.of(anchor.getUUID()));
        if (anchor == null) {
            getPersistentData().remove(KEY_ANCHOR);
        } else {
            getPersistentData().putString(KEY_ANCHOR, anchor.getUUID().toString());
        }
    }

    public Optional<UUID> anchorId() {
        return entityData.get(ANCHOR);
    }

    public void setGroupId(@Nullable UUID groupId) {
        entityData.set(GROUP, Optional.ofNullable(groupId));
        if (groupId == null) {
            getPersistentData().remove(KEY_GROUP);
        } else {
            getPersistentData().putString(KEY_GROUP, groupId.toString());
        }
    }

    public Optional<UUID> groupId() {
        return entityData.get(GROUP);
    }

    private void setFixedEnd(Vec3 end) {
        entityData.set(END_X, (float)end.x);
        entityData.set(END_Y, (float)end.y);
        entityData.set(END_Z, (float)end.z);
    }

    private Vec3 fixedEnd() {
        return new Vec3(entityData.get(END_X), entityData.get(END_Y), entityData.get(END_Z));
    }

    @Nullable
    public Entity anchorEntity() {
        return findEntity(anchorId().orElse(null));
    }

    @Nullable
    public LivingEntity heldTarget() {
        Entity entity = findEntity(targetId().orElse(null));
        return entity instanceof LivingEntity living ? living : null;
    }

    @Nullable
    private Entity findEntity(@Nullable UUID id) {
        if (id == null) {
            return null;
        }
        if (level() instanceof ServerLevel serverLevel) {
            return serverLevel.getEntity(id);
        }
        AABB search = getBoundingBox().inflate(Math.max(64.0D, maxLength + 16.0D));
        return level().getEntities(this, search, candidate -> id.equals(candidate.getUUID())).stream()
                .findFirst().orElse(null);
    }

    public Vec3 anchorPoint(float partialTick) {
        Entity anchor = anchorEntity();
        if (anchor == null) {
            if (constructMode() == MODE_TRAP) {
                Vec3 midpoint = interpolatedPosition(this, partialTick);
                return midpoint.scale(2.0D).subtract(targetPoint(partialTick));
            }
            return position();
        }
        return mouthPoint(anchor, partialTick);
    }

    public Vec3 targetPoint(float partialTick) {
        Entity anchor = anchorEntity();
        if (constructMode() == MODE_STRIKE && anchor != null) {
            return strikeEnd(anchor, partialTick);
        }
        LivingEntity target = heldTarget();
        return target == null ? fixedEnd() : targetPoint(target, partialTick);
    }

    public float extensionProgress(float partialTick) {
        float age = tickCount + partialTick;
        if (constructMode() == MODE_TRAP) {
            return 1.0F;
        }
        float extendTicks = Math.min(2.0F, Math.max(1.0F, duration * 0.5F));
        float retractStart = Math.max(extendTicks, duration - 2.0F);
        if (age < extendTicks) {
            return Mth.clamp(age / extendTicks, 0.0F, 1.0F);
        }
        if (age <= retractStart) {
            return 1.0F;
        }
        return Mth.clamp((duration - age) / Math.max(1.0F, duration - retractStart), 0.0F, 1.0F);
    }

    public static boolean hasDynamicTongueFor(Entity anchor) {
        return anchor != null && !anchor.level().getEntitiesOfClass(TongueEntity.class,
                anchor.getBoundingBox().inflate(128.0D), tongue -> tongue.isAlive()
                        && tongue.anchorId().filter(anchor.getUUID()::equals).isPresent()).isEmpty();
    }

    /** Mouth origin follows the original Toad's facing instead of growing from its body center. */
    public static Vec3 mouthPoint(Entity anchor, float partialTick) {
        Vec3 position = interpolatedPosition(anchor, partialTick);
        float yaw = Mth.rotLerp(partialTick, anchor.yRotO, anchor.getYRot());
        double radians = Math.toRadians(yaw);
        Vec3 forward = new Vec3(-Math.sin(radians), 0.0D, Math.cos(radians));
        // Server fallback is the original tongue bone pivot. The client renderer replaces this
        // with the tracked animated world-space pivot after the base Toad has rendered once.
        return position.add(forward.scale(TONGUE_ROOT_FORWARD))
                .add(0.0D, TONGUE_ROOT_HEIGHT, 0.0D);
    }

    private static Vec3 interpolatedPosition(Entity entity, float partialTick) {
        return new Vec3(Mth.lerp(partialTick, entity.xOld, entity.getX()),
                Mth.lerp(partialTick, entity.yOld, entity.getY()),
                Mth.lerp(partialTick, entity.zOld, entity.getZ()));
    }

    private static Vec3 targetPoint(LivingEntity target, float partialTick) {
        return interpolatedPosition(target, partialTick)
                .add(0.0D, target.getBbHeight() * 0.52D, 0.0D);
    }

    @Override
    public void tick() {
        super.tick();
        Entity anchor = anchorEntity();
        LivingEntity target = heldTarget();
        boolean trap = constructMode() == MODE_TRAP;
        if (anchor == null || trap && target == null) {
            if (!level().isClientSide) {
                finish(anchor);
            }
            return;
        }
        Vec3 end = trap && target != null ? targetPoint(target, 1.0F) : strikeEnd(anchor, 1.0F);
        if (trap) {
            setFixedEnd(end);
        }
        updateSegment(anchor, end);
        if (level().isClientSide) {
            return;
        }
        boolean strikeExpired = !trap && (tickCount >= duration
                || anchor.position().distanceToSqr(end) > maxLength * maxLength);
        if (!anchor.isAlive() || target != null && !target.isAlive() || strikeExpired) {
            finish(anchor);
            return;
        }
        setConstructProgress(extensionProgress(0.0F));
        if (trap) {
            UUID group = groupId().orElse(getUUID());
            if (frozenGroup(target).filter(group::equals).isEmpty()) {
                finish(anchor);
                return;
            }
            maintainFreeze(target, group, lockPoint);
            getPersistentData().putString(KEY_TARGET, target.getUUID().toString());
        }
        Vec3 visualTip = mouthPoint(anchor, 1.0F).lerp(end, extensionProgress(0.0F));
        ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.FALLING_HONEY,
                visualTip.x, visualTip.y, visualTip.z, 2, 0.2D, 0.2D, 0.2D, 0.01D);
    }

    private void updateSegment(Entity anchor, Vec3 end) {
        Vec3 start = mouthPoint(anchor, 1.0F);
        Vec3 midpoint = start.add(end).scale(0.5D);
        setPos(midpoint.x, midpoint.y, midpoint.z);
        setBoundingBox(new AABB(start, end).inflate(0.28D));
    }

    private Vec3 strikeEnd(Entity anchor, float partialTick) {
        return mouthPoint(anchor, partialTick).add(fixedEnd());
    }

    /**
     * Manager-facing freeze primitive. Reapplying a two-tick lease lets any surviving tongue keep the
     * victim rooted, while breaking the last tongue naturally releases it without global bookkeeping.
     */
    public static void maintainFreeze(LivingEntity target, UUID groupId, Vec3 lockPoint) {
        CompoundTag data = target.getPersistentData();
        data.putLong(KEY_FREEZE_UNTIL, target.level().getGameTime() + 2L);
        data.putString(KEY_FREEZE_GROUP, groupId.toString());
        target.teleportTo(lockPoint.x, lockPoint.y, lockPoint.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        target.resetFallDistance();
    }

    public static boolean isFrozenByTongues(LivingEntity target) {
        return target.getPersistentData().getLong(KEY_FREEZE_UNTIL) >= target.level().getGameTime();
    }

    public static Optional<UUID> frozenGroup(LivingEntity target) {
        return Optional.ofNullable(TenShadowsData.uuid(target.getPersistentData(), KEY_FREEZE_GROUP));
    }

    public static void releaseFreeze(LivingEntity target, UUID groupId) {
        if (target == null || groupId == null
                || frozenGroup(target).filter(groupId::equals).isEmpty()) {
            return;
        }
        target.getPersistentData().remove(KEY_FREEZE_UNTIL);
        target.getPersistentData().remove(KEY_FREEZE_GROUP);
    }

    private void finish(Entity anchor) {
        if (anchor != null && constructMode() == MODE_TRAP) {
            setAnchorMouthHeld(anchor, false);
        }
        if (level() instanceof ServerLevel serverLevel) {
            Vec3 endpoint = effectEndpoint(anchor);
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.ITEM_SLIME,
                    endpoint.x, endpoint.y, endpoint.z, 8, 0.32D, 0.22D, 0.32D, 0.045D);
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                    endpoint.x, endpoint.y, endpoint.z, 5, 0.25D, 0.18D, 0.25D, 0.035D);
            level().playSound(null, BlockPos.containing(endpoint), SoundEvents.FROG_TONGUE,
                    SoundSource.PLAYERS, 0.45F, 1.35F);
        }
        boolean trap = constructMode() == MODE_TRAP;
        discard();
        if (trap) {
            ToadCombatController.onTrapTongueRemoved(this);
        }
    }

    private Vec3 effectEndpoint(@Nullable Entity anchor) {
        if (anchor == null) {
            return position();
        }
        if (constructMode() == MODE_STRIKE) {
            return strikeEnd(anchor, 1.0F);
        }
        LivingEntity target = heldTarget();
        return target == null ? position() : targetPoint(target, 1.0F);
    }

    private void setAnchorMouthHeld(Entity anchor, boolean held) {
        if (anchor instanceof ToadEntity toad) {
            toad.getEntityData().set(ToadEntity.SHOOT, held);
            // Trap mouths are posed by the model mixin; never replay a lash clip for a fixed tether.
            toad.setAnimation("empty");
        }
    }

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        Entity anchor = anchorEntity();
        if (anchor != null) {
            setAnchorMouthHeld(anchor, false);
        }
        if (level() instanceof ServerLevel serverLevel) {
            Vec3 endpoint = effectEndpoint(anchor);
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.ITEM_SLIME,
                    endpoint.x, endpoint.y, endpoint.z, 14, 0.45D, 0.3D, 0.45D, 0.08D);
            level().playSound(null, BlockPos.containing(endpoint), SoundEvents.SLIME_HURT,
                    SoundSource.PLAYERS, 0.8F, 1.25F);
        }
        if (constructMode() == MODE_TRAP) {
            setHealth(0.0F);
            discard();
            ToadCombatController.onTrapTongueRemoved(this);
            return;
        }
        super.die(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (constructMode() != MODE_TRAP) {
            return super.hurt(source, amount);
        }
        Entity attacker = source.getEntity();
        if (amount <= 0.0F || isInvulnerableTo(source) || !isAlive()
                || attacker != null && isAlliedTo(attacker)) {
            return false;
        }
        if (level().isClientSide) {
            return true;
        }
        // Each accepted hit removes exactly one point, independent of raw damage scaling.
        if (invulnerableTime > 0) {
            return false;
        }
        int remaining = Math.max(0, getPersistentData().getInt(KEY_HITS_REMAINING) - 1);
        getPersistentData().putInt(KEY_HITS_REMAINING, remaining);
        invulnerableTime = 10;
        hurtTime = hurtDuration = 10;
        if (remaining <= 0) {
            die(source);
        } else {
            setHealth(remaining);
            level().broadcastEntityEvent(this, (byte)2);
            playSound(SoundEvents.SLIME_HURT, 0.65F, 1.15F + random.nextFloat() * 0.2F);
        }
        return true;
    }

    private static int durabilityHits(float configuredHealth) {
        return Math.max(8, Math.round(configuredHealth / 10.0F));
    }

    @Override
    public boolean isPickable() {
        return constructMode() == MODE_TRAP;
    }

    @Override
    public boolean canBeCollidedWith() {
        return constructMode() == MODE_TRAP;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        anchorId().ifPresent(id -> tag.putString(KEY_ANCHOR, id.toString()));
        targetId().ifPresent(id -> tag.putString(KEY_TARGET, id.toString()));
        groupId().ifPresent(id -> tag.putString(KEY_GROUP, id.toString()));
        tag.putInt(KEY_DURATION, duration);
        tag.putDouble(KEY_MAX_LENGTH, maxLength);
        tag.putDouble(KEY_LOCK_X, lockPoint.x);
        tag.putDouble(KEY_LOCK_Y, lockPoint.y);
        tag.putDouble(KEY_LOCK_Z, lockPoint.z);
        tag.putInt(KEY_HITS_REMAINING, getPersistentData().getInt(KEY_HITS_REMAINING));
        tag.putDouble("TongueEndX", entityData.get(END_X));
        tag.putDouble("TongueEndY", entityData.get(END_Y));
        tag.putDouble("TongueEndZ", entityData.get(END_Z));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(ANCHOR, Optional.ofNullable(TenShadowsData.uuid(tag, KEY_ANCHOR)));
        entityData.set(GROUP, Optional.ofNullable(TenShadowsData.uuid(tag, KEY_GROUP)));
        duration = tag.getInt(KEY_DURATION);
        maxLength = tag.getDouble(KEY_MAX_LENGTH);
        lockPoint = new Vec3(tag.getDouble(KEY_LOCK_X), tag.getDouble(KEY_LOCK_Y), tag.getDouble(KEY_LOCK_Z));
        int hits = Math.max(1, tag.getInt(KEY_HITS_REMAINING));
        getPersistentData().putInt(KEY_HITS_REMAINING, hits);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(hits);
        setHealth(Math.min(getHealth(), hits));
        setFixedEnd(new Vec3(tag.getDouble("TongueEndX"), tag.getDouble("TongueEndY"),
                tag.getDouble("TongueEndZ")));
    }
}
