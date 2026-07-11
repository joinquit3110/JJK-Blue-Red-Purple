package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.util.DomainAddonUtils;
import net.mcreator.jujutsucraft.addon.combat.NpcMartialProfile;
import net.mcreator.jujutsucraft.procedures.EntityAutoGuardProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EntityAutoGuardProcedure.class, remap = false)
public class EntityAutoGuardChargeThreatMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$suppressAutoGuardAgainstUncommittedSource(LevelAccessor world, Entity entity,
            Entity sourceentity, CallbackInfo ci) {
        if (world == null || entity == null || sourceentity == null || world.isClientSide()) {
            return;
        }
        LivingEntity owner = DomainAddonUtils.resolveOwnerEntity(world, sourceentity);
        if (NpcMartialProfile.shouldSuppressSourceAutoGuard(entity, sourceentity)
                || (owner != null && owner != entity && NpcMartialProfile.shouldSuppressSourceAutoGuard(entity, owner))
                || NpcMartialProfile.shouldSuppressCandidateReactionDuringTargetStartup(entity, sourceentity)) {
            ci.cancel();
        }
    }
}
