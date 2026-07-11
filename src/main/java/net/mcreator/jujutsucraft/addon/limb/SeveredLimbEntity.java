package net.mcreator.jujutsucraft.addon.limb;

import java.util.Optional;
import java.util.UUID;
import net.mcreator.jujutsucraft.addon.limb.LimbEntityRegistry;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

/**
 * Physical detached limb entity spawned when a limb is severed.
 *
 * <p>The entity stores which limb it represents, who it came from, a small amount of cosmetic state,
 * and simple falling/bouncing physics before despawning after a short lifetime.</p>
 */
public class SeveredLimbEntity
extends Entity {
    /** Synced integer id identifying which limb this entity represents. */
    private static final EntityDataAccessor<Integer> LIMB_TYPE_ID = SynchedEntityData.defineId(SeveredLimbEntity.class, (EntityDataSerializer)EntityDataSerializers.INT);
    /** Synced owner UUID used for skin selection and source tracking. */
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(SeveredLimbEntity.class, (EntityDataSerializer)EntityDataSerializers.OPTIONAL_UUID);
    /** Synced owner name retained for display/debug information. */
    private static final EntityDataAccessor<String> OWNER_NAME = SynchedEntityData.defineId(SeveredLimbEntity.class, (EntityDataSerializer)EntityDataSerializers.STRING);
    /** Synced owner entity type id used to avoid player-skin fallback for NPC limbs. */
    private static final EntityDataAccessor<String> OWNER_TYPE_ID = SynchedEntityData.defineId(SeveredLimbEntity.class, (EntityDataSerializer)EntityDataSerializers.STRING);
    /** Synced flag indicating whether the originating player used the slim model variant. */
    private static final EntityDataAccessor<Boolean> SLIM_MODEL = SynchedEntityData.defineId(SeveredLimbEntity.class, (EntityDataSerializer)EntityDataSerializers.BOOLEAN);
    /** Synced flag preserving whether the originating owner should drip curse-purple blood. */
    private static final EntityDataAccessor<Boolean> CURSE_BLOOD = SynchedEntityData.defineId(SeveredLimbEntity.class, (EntityDataSerializer)EntityDataSerializers.BOOLEAN);
    /** Client-side blood drip particle used while the detached limb is still fresh. */
    private static final DustParticleOptions BLOOD_DRIP = new DustParticleOptions(new Vector3f(0.5f, 0.02f, 0.02f), 0.6f);
    /** Client-side purple blood drip particle used for cursed-spirit detached limbs. */
    private static final DustParticleOptions CURSE_BLOOD_DRIP = new DustParticleOptions(new Vector3f(0.45f, 0.04f, 0.62f), 0.6f);
    /** Maximum lifetime before the detached limb despawns, measured in ticks. */
    private static final int MAX_LIFETIME = 200;
    private static final double GRAVITY = 0.055D;
    private static final double AIR_DRAG = 0.985D;
    private static final double GROUND_FRICTION = 0.62D;
    private static final double MAX_HORIZONTAL_SPEED = 0.22D;
    private static final double MAX_UPWARD_SPEED = 0.16D;
    private static final double MAX_FALL_SPEED = -0.48D;
    private static final double STOP_SPEED_SQR = 4.0E-4D;
    /** Number of ticks this detached limb has existed. */
    private int lifetime = 0;
    /** Cosmetic X-axis rotation used by the renderer. */
    private float rotX;
    /** Cosmetic Z-axis rotation used by the renderer. */
    private float rotZ;
    /** Previous tick X-axis rotation used for smooth client interpolation. */
    private float prevRotX;
    /** Previous tick Z-axis rotation used for smooth client interpolation. */
    private float prevRotZ;

    /**
     * Base constructor used by the entity type registration and spawning system.
     *
     * @param type registered entity type
     * @param level level the entity exists in
     */
    public SeveredLimbEntity(EntityType<?> type, Level level) {
        super(type, level);
        // Start with random tumble angles so detached limbs do not all look identical on spawn.
        this.rotX = level.getRandom().nextFloat() * 360.0f;
        this.rotZ = level.getRandom().nextFloat() * 360.0f;
        this.prevRotX = this.rotX;
        this.prevRotZ = this.rotZ;
    }

    /**
     * Convenience constructor used when spawning a detached limb from an owner.
     *
     * @param level level the entity exists in
     * @param owner entity that lost the limb
     * @param limbType limb represented by this detached entity
     */
    public SeveredLimbEntity(Level level, LivingEntity owner, LimbType limbType) {
        this((EntityType)LimbEntityRegistry.SEVERED_LIMB.get(), level);
        this.entityData.set(LIMB_TYPE_ID, limbType.getIndex());
        this.entityData.set(OWNER_UUID, Optional.of(owner.getUUID()));
        this.entityData.set(OWNER_NAME, owner.getName().getString());
        ResourceLocation ownerTypeId = ForgeRegistries.ENTITY_TYPES.getKey(owner.getType());
        this.entityData.set(OWNER_TYPE_ID, ownerTypeId != null ? ownerTypeId.toString() : "");
        this.entityData.set(SLIM_MODEL, false);
        this.entityData.set(CURSE_BLOOD, JjcNpcLimbAllowlist.isCurseLike(owner));
    }

    /**
     * Defines all synced data parameters required on both client and server.
     */
    protected void defineSynchedData() {
        this.entityData.define(LIMB_TYPE_ID, 0);
        this.entityData.define(OWNER_UUID, Optional.empty());
        this.entityData.define(OWNER_NAME, "");
        this.entityData.define(OWNER_TYPE_ID, "");
        this.entityData.define(SLIM_MODEL, false);
        this.entityData.define(CURSE_BLOOD, false);
    }

    /**
     * Returns the represented limb type.
     *
     * @return resolved limb type, or {@code null} if the synced id is invalid
     */
    public LimbType getLimbType() {
        return LimbType.fromIndex((Integer)this.entityData.get(LIMB_TYPE_ID));
    }

    /**
     * Returns the UUID of the original owner when known.
     *
     * @return optional owner UUID
     */
    public Optional<UUID> getOwnerUUID() {
        return (Optional)this.entityData.get(OWNER_UUID);
    }

    /**
     * Returns the stored owner name.
     *
     * @return owner display name snapshot
     */
    public String getOwnerName() {
        return (String)this.entityData.get(OWNER_NAME);
    }

    /**
     * Returns the stored owner entity type id.
     *
     * @return owner type id, such as {@code minecraft:player} or {@code jujutsucraft:sukuna}
     */
    public String getOwnerTypeId() {
        return (String)this.entityData.get(OWNER_TYPE_ID);
    }

    /**
     * Returns whether the renderer should use the slim player model.
     *
     * @return {@code true} for the slim model variant
     */
    public boolean isSlimModel() {
        return (Boolean)this.entityData.get(SLIM_MODEL);
    }

    /**
     * Returns the cosmetic X-axis tumble rotation.
     *
     * @return X rotation in degrees
     */
    public float getLimbRotX() {
        return this.rotX;
    }

    public float getLimbRotX(float partialTick) {
        return this.prevRotX + (this.rotX - this.prevRotX) * partialTick;
    }

    /**
     * Returns the cosmetic Z-axis tumble rotation.
     *
     * @return Z rotation in degrees
     */
    public float getLimbRotZ() {
        return this.rotZ;
    }

    public float getLimbRotZ(float partialTick) {
        return this.prevRotZ + (this.rotZ - this.prevRotZ) * partialTick;
    }

    /**
     * Updates lifetime, simple physics, and client blood drip particles.
     */
    public void tick() {
        super.tick();
        this.prevRotX = this.rotX;
        this.prevRotZ = this.rotZ;
        ++this.lifetime;
        if (this.lifetime > MAX_LIFETIME && !this.level().isClientSide) {
            this.discard();
            return;
        }
        Vec3 motion = this.clampMotion(this.getDeltaMovement());
        if (!this.onGround()) {
            motion = this.clampMotion(motion.add(0.0, -GRAVITY, 0.0));
            float tumble = (float)Math.min(5.0D, 1.2D + motion.length() * 14.0D);
            this.rotX += tumble;
            this.rotZ += tumble * 0.62f;
        }
        this.move(MoverType.SELF, motion);
        if (this.onGround()) {
            motion = new Vec3(motion.x * GROUND_FRICTION, 0.0, motion.z * GROUND_FRICTION);
            if (motion.horizontalDistanceSqr() < STOP_SPEED_SQR) {
                motion = Vec3.ZERO;
            }
        } else {
            motion = new Vec3(motion.x * AIR_DRAG, motion.y * AIR_DRAG, motion.z * AIR_DRAG);
        }
        this.setDeltaMovement(this.clampMotion(motion));
        if (this.level().isClientSide && this.lifetime < 100 && this.level().getRandom().nextInt(3) == 0) {
            // Early in its lifetime the limb occasionally emits a blood drip particle for extra feedback.
            this.level().addParticle((ParticleOptions)this.bloodDripParticle(), this.getX() + this.level().getRandom().nextGaussian() * 0.05, this.getY() + 0.1, this.getZ() + this.level().getRandom().nextGaussian() * 0.05, 0.0, -0.03, 0.0);
        }
    }

    private DustParticleOptions bloodDripParticle() {
        return (Boolean)this.entityData.get(CURSE_BLOOD) || JjcNpcLimbAllowlist.isCurseLikeId(this.getOwnerTypeId()) ? CURSE_BLOOD_DRIP : BLOOD_DRIP;
    }

    private Vec3 clampMotion(Vec3 motion) {
        if (motion == null) {
            return Vec3.ZERO;
        }
        double x = motion.x;
        double z = motion.z;
        double horizontal = Math.sqrt(x * x + z * z);
        if (horizontal > MAX_HORIZONTAL_SPEED) {
            double scale = MAX_HORIZONTAL_SPEED / horizontal;
            x *= scale;
            z *= scale;
        }
        double y = Math.max(MAX_FALL_SPEED, Math.min(MAX_UPWARD_SPEED, motion.y));
        return new Vec3(x, y, z);
    }

    /**
     * Restores detached limb state from saved entity data.
     *
     * @param tag saved entity NBT
     */
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.entityData.set(LIMB_TYPE_ID, tag.getInt("LimbType"));
        if (tag.hasUUID("OwnerUUID")) {
            this.entityData.set(OWNER_UUID, Optional.of(tag.getUUID("OwnerUUID")));
        }
        this.entityData.set(OWNER_NAME, tag.getString("OwnerName"));
        this.entityData.set(OWNER_TYPE_ID, tag.getString("OwnerTypeId"));
        this.entityData.set(SLIM_MODEL, tag.getBoolean("SlimModel"));
        this.entityData.set(CURSE_BLOOD, tag.getBoolean("CurseBlood") || JjcNpcLimbAllowlist.isCurseLikeId(tag.getString("OwnerTypeId")));
        this.lifetime = tag.getInt("Lifetime");
        this.rotX = tag.getFloat("RotX");
        this.rotZ = tag.getFloat("RotZ");
        this.prevRotX = this.rotX;
        this.prevRotZ = this.rotZ;
    }

    /**
     * Saves detached limb state into entity NBT.
     *
     * @param tag target entity NBT
     */
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("LimbType", ((Integer)this.entityData.get(LIMB_TYPE_ID)).intValue());
        this.getOwnerUUID().ifPresent(uuid -> tag.putUUID("OwnerUUID", uuid));
        tag.putString("OwnerName", this.getOwnerName());
        tag.putString("OwnerTypeId", this.getOwnerTypeId());
        tag.putBoolean("SlimModel", this.isSlimModel());
        tag.putBoolean("CurseBlood", (Boolean)this.entityData.get(CURSE_BLOOD));
        tag.putInt("Lifetime", this.lifetime);
        tag.putFloat("RotX", this.rotX);
        tag.putFloat("RotZ", this.rotZ);
    }

    /**
     * Creates the vanilla/Forge spawn packet for this custom entity.
     *
     * @return network packet used to spawn the entity on clients
     */
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket((Entity)this);
    }

    /**
     * Prevents the detached limb from being targeted as a pickable hitbox.
     *
     * @return always {@code false}
     */
    public boolean isPickable() {
        return false;
    }
}
