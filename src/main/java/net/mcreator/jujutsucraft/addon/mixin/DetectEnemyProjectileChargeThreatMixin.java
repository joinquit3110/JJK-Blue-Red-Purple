package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.NpcMartialProfile;
import net.mcreator.jujutsucraft.addon.util.DomainAddonUtils;
import net.mcreator.jujutsucraft.procedures.DetectEnemyProjectileProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DetectEnemyProjectileProcedure.class, remap = false)
public class DetectEnemyProjectileChargeThreatMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$ignoreUncommittedChargeProjectiles(Entity entity, Entity entityiterator,
            CallbackInfoReturnable<Boolean> cir) {
        if (entityiterator == null) {
            return;
        }
        CompoundTag projectileData = entityiterator.getPersistentData();
        if (NpcMartialProfile.shouldIgnoreScriptedProjectileForNpcDefense(
                entityTypeId(entityiterator), projectileData)) {
            cir.setReturnValue(false);
            return;
        }
        LivingEntity owner = DomainAddonUtils.resolveOwnerEntity(entityiterator);
        if (owner != null && owner != entity
                && NpcMartialProfile.isUncommittedStartup(owner.getPersistentData(), owner.tickCount)) {
            cir.setReturnValue(false);
            return;
        }
        if (NpcMartialProfile.shouldSuppressProjectileReactionForSelfTarget(entity, entityiterator)) {
            cir.setReturnValue(false);
        }
    }

    private static String entityTypeId(Entity entity) {
        ResourceLocation id = entity == null ? null : ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return id == null ? "" : id.toString();
    }
}
