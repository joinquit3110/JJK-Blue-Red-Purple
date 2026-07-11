package net.mcreator.jujutsucraft.addon.tenshadows.entity.dog;

import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsConstructEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Lingering hostile-only shadow left where an incomplete hound lands. */
public final class ShadowZoneEntity extends TenShadowsConstructEntity {
    private double radius = 3.0D;
    private int lifetime = 120;
    private int age;

    public ShadowZoneEntity(EntityType<? extends ShadowZoneEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setInvulnerable(true);
        noPhysics = true;
    }

    public static ShadowZoneEntity spawn(ServerLevel level, LivingEntity owner, Vec3 position,
                                         double radius, int lifetime) {
        ShadowZoneEntity zone = TenShadowsEntities.SHADOW_ZONE.get().create(level);
        if (zone == null) {
            throw new IllegalStateException("Unable to create Ten Shadows shadow zone");
        }
        zone.setOwner(owner);
        TenShadowsData.markOwned(zone, owner, 2);
        zone.radius = Math.max(0.5D, radius);
        zone.lifetime = Math.max(1, lifetime);
        zone.setPos(position.x, position.y + 0.03D, position.z);
        level.addFreshEntity(zone);
        return zone;
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            return;
        }
        if (!(level() instanceof ServerLevel serverLevel) || ++age > lifetime) {
            discard();
            return;
        }
        LivingEntity owner = owner();
        if (owner == null || !owner.isAlive()) {
            discard();
            return;
        }

        AABB effectBox = AABB.ofSize(position(), radius * 2.0D, 1.5D, radius * 2.0D);
        for (LivingEntity target : serverLevel.getEntitiesOfClass(LivingEntity.class, effectBox,
                candidate -> TenShadowsData.isHostile(owner, candidate)
                        && candidate.distanceToSqr(position()) <= radius * radius)) {
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, false, true));
        }

        if ((age & 1) == 0) {
            int particles = Math.max(3, (int) Math.ceil(radius * 2.0D));
            serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.08D, getZ(), particles,
                    radius * 0.55D, 0.035D, radius * 0.55D, 0.005D);
            serverLevel.sendParticles(ParticleTypes.ASH, getX(), getY() + 0.05D, getZ(), particles,
                    radius * 0.7D, 0.02D, radius * 0.7D, 0.002D);
        }
        setConstructProgress((float) age / (float) lifetime);
    }

    public double radius() {
        return radius;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("TsZoneRadius", radius);
        tag.putInt("TsZoneLifetime", lifetime);
        tag.putInt("TsZoneAge", age);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        radius = Math.max(0.5D, tag.getDouble("TsZoneRadius"));
        lifetime = Math.max(1, tag.getInt("TsZoneLifetime"));
        age = Math.max(0, tag.getInt("TsZoneAge"));
    }
}
