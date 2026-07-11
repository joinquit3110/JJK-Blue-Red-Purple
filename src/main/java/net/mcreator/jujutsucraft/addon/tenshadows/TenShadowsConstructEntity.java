package net.mcreator.jujutsucraft.addon.tenshadows;

import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

public abstract class TenShadowsConstructEntity extends PathfinderMob implements GeoEntity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(
            TenShadowsConstructEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Optional<UUID>> TARGET = SynchedEntityData.defineId(
            TenShadowsConstructEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(
            TenShadowsConstructEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> PROGRESS = SynchedEntityData.defineId(
            TenShadowsConstructEntity.class, EntityDataSerializers.FLOAT);
    private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);

    protected TenShadowsConstructEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setNoAi(true);
        xpReward = 0;
        getPersistentData().putBoolean(TenShadowsData.KEY_VARIANT, true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(OWNER, Optional.empty());
        entityData.define(TARGET, Optional.empty());
        entityData.define(MODE, 0);
        entityData.define(PROGRESS, 0.0F);
    }

    public void setOwner(@Nullable Entity owner) {
        entityData.set(OWNER, owner == null ? Optional.empty() : Optional.of(owner.getUUID()));
    }

    public Optional<UUID> ownerId() {
        return entityData.get(OWNER);
    }

    @Nullable
    public LivingEntity owner() {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        Entity entity = ownerId().map(serverLevel::getEntity).orElse(null);
        return entity instanceof LivingEntity living ? living : null;
    }

    public void setTargetEntity(@Nullable Entity target) {
        entityData.set(TARGET, target == null ? Optional.empty() : Optional.of(target.getUUID()));
    }

    public Optional<UUID> targetId() {
        return entityData.get(TARGET);
    }

    @Nullable
    public LivingEntity targetEntity() {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        Entity entity = targetId().map(serverLevel::getEntity).orElse(null);
        return entity instanceof LivingEntity living ? living : null;
    }

    public int constructMode() {
        return entityData.get(MODE);
    }

    public void setConstructMode(int mode) {
        entityData.set(MODE, mode);
    }

    public float constructProgress() {
        return entityData.get(PROGRESS);
    }

    public void setConstructProgress(float progress) {
        entityData.set(PROGRESS, progress);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        if (other != null && ownerId().filter(other.getUUID()::equals).isPresent()) {
            return true;
        }
        LivingEntity owner = owner();
        return owner != null && (owner.isAlliedTo(other) || other != null && other.isAlliedTo(owner)
                || TenShadowsData.isOwnedBy(other, owner)
                || other instanceof LivingEntity living && !TenShadowsData.canDamage(owner, living));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (attacker != null && isAlliedTo(attacker)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Construct poses are driven directly from synced mode/progress in their GeoModel classes.
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animationCache;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ownerId().ifPresent(id -> tag.putUUID("TsOwner", id));
        targetId().ifPresent(id -> tag.putUUID("TsTarget", id));
        tag.putInt("TsMode", constructMode());
        tag.putFloat("TsProgress", constructProgress());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(OWNER, tag.hasUUID("TsOwner") ? Optional.of(tag.getUUID("TsOwner")) : Optional.empty());
        entityData.set(TARGET, tag.hasUUID("TsTarget") ? Optional.of(tag.getUUID("TsTarget")) : Optional.empty());
        setConstructMode(tag.getInt("TsMode"));
        setConstructProgress(tag.getFloat("TsProgress"));
    }
}
