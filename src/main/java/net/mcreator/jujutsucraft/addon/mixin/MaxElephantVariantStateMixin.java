package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.ElephantVisualState;
import net.mcreator.jujutsucraft.entity.MaxElephantEntity;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the variant fall/impact pose visible on clients instead of relying on unsynced persistent NBT. */
@Mixin(value = MaxElephantEntity.class, remap = false)
public abstract class MaxElephantVariantStateMixin implements ElephantVisualState {
    @Unique
    private static final EntityDataAccessor<Integer> JJKBRP_MODE = SynchedEntityData.defineId(
            MaxElephantEntity.class, EntityDataSerializers.INT);
    @Unique
    private static final EntityDataAccessor<Boolean> JJKBRP_LANDED = SynchedEntityData.defineId(
            MaxElephantEntity.class, EntityDataSerializers.BOOLEAN);
    @Unique
    private static final EntityDataAccessor<Integer> JJKBRP_LANDED_AGE = SynchedEntityData.defineId(
            MaxElephantEntity.class, EntityDataSerializers.INT);
    @Unique
    private static final EntityDataAccessor<Integer> JJKBRP_OWNER_ID = SynchedEntityData.defineId(
            MaxElephantEntity.class, EntityDataSerializers.INT);
    @Unique
    private static final EntityDataAccessor<Float> JJKBRP_DAMAGE_MULTIPLIER = SynchedEntityData.defineId(
            MaxElephantEntity.class, EntityDataSerializers.FLOAT);

    @Inject(
            method = "<init>(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;)V",
            at = @At("TAIL"),
            remap = false)
    private void jjkbrp$defineVariantState(EntityType<?> type, Level level, CallbackInfo ci) {
        SynchedEntityData data = ((MaxElephantEntity)(Object)this).getEntityData();
        data.define(JJKBRP_MODE, 0);
        data.define(JJKBRP_LANDED, false);
        data.define(JJKBRP_LANDED_AGE, 0);
        data.define(JJKBRP_OWNER_ID, -1);
        data.define(JJKBRP_DAMAGE_MULTIPLIER, 1.0F);
    }

    @Override
    public int jjkbrp$getMode() {
        return ((MaxElephantEntity)(Object)this).getEntityData().get(JJKBRP_MODE);
    }

    @Override
    public boolean jjkbrp$hasLanded() {
        return ((MaxElephantEntity)(Object)this).getEntityData().get(JJKBRP_LANDED);
    }

    @Override
    public int jjkbrp$getLandedAge() {
        return ((MaxElephantEntity)(Object)this).getEntityData().get(JJKBRP_LANDED_AGE);
    }

    @Override
    public int jjkbrp$getOwnerEntityId() {
        return ((MaxElephantEntity)(Object)this).getEntityData().get(JJKBRP_OWNER_ID);
    }

    @Override
    public float jjkbrp$getDamageMultiplier() {
        return Math.max(1.0F,
                ((MaxElephantEntity)(Object)this).getEntityData().get(JJKBRP_DAMAGE_MULTIPLIER));
    }

    @Override
    public void jjkbrp$setVisualState(int mode, boolean landed, int landedAge,
            int ownerEntityId, float damageMultiplier) {
        SynchedEntityData data = ((MaxElephantEntity)(Object)this).getEntityData();
        data.set(JJKBRP_MODE, mode);
        data.set(JJKBRP_LANDED, landed);
        data.set(JJKBRP_LANDED_AGE, Math.max(0, landedAge));
        data.set(JJKBRP_OWNER_ID, ownerEntityId);
        data.set(JJKBRP_DAMAGE_MULTIPLIER,
                Float.isFinite(damageMultiplier) ? Math.max(1.0F, damageMultiplier) : 1.0F);
    }
}
