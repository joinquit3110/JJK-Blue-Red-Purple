package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsTargeting;
import net.mcreator.jujutsucraft.procedures.FollowEntityProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stops JJC's owner teleport from fighting the addon's selected-ally anchor. */
@Mixin(value = FollowEntityProcedure.class, remap = false)
public abstract class TenShadowsFollowAnchorMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$keepSummonWithSelectedAlly(LevelAccessor world, Entity summon, CallbackInfo ci) {
        if (world == null || world.isClientSide() || !TenShadowsData.isBaseSummon(summon)) {
            return;
        }
        LivingEntity owner = TenShadowsData.ownerOf(summon);
        LivingEntity ally = owner == null ? null : TenShadowsTargeting.protectedAlly(owner);
        if (ally != null && ally.isAlive() && TenShadowsRules.enabled(owner, TenShadowsRules.BEHAVIOR)) {
            ci.cancel();
        }
    }
}
