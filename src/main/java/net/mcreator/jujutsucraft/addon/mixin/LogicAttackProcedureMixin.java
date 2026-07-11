package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.DodgeSystem;
import net.mcreator.jujutsucraft.addon.combat.GuardSystem;
import net.mcreator.jujutsucraft.addon.combat.NpcCombatBrain;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsTargeting;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LogicAttackProcedure.class, remap = false)
public class LogicAttackProcedureMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$skipHeldDeflectProjectileCollision(LevelAccessor world, Entity entity,
                                                                   Entity entityiterator,
                                                                   CallbackInfoReturnable<Boolean> cir) {
        if (TenShadowsData.isBaseSummon(entity)) {
            LivingEntity owner = TenShadowsData.ownerOf(entity);
            if (owner != null && TenShadowsTargeting.protectedAlly(owner) == entityiterator) {
                cir.setReturnValue(false);
                return;
            }
        }
        if ((entity != null && entity.getPersistentData().getBoolean("jjkbrp_deflect_holding"))
                || (entityiterator != null && entityiterator.getPersistentData().getBoolean("jjkbrp_deflect_holding"))
                || GuardSystem.isDeflectSafeHit(entity, entityiterator)) {
            cir.setReturnValue(false);
            return;
        }
        if (NpcCombatBrain.isForcedHostileAttack(world, entity, entityiterator)) {
            cir.setReturnValue(true);
            return;
        }
        if (entityiterator instanceof Player player && player.isCreative()
                && (isGuarding(player) || DodgeSystem.hasActiveDodgeIframe(player))) {
            cir.setReturnValue(true);
        }
    }

    private static boolean isGuarding(LivingEntity entity) {
        return entity != null
                && (entity.getPersistentData().getBoolean("guard")
                || entity.hasEffect((MobEffect) JujutsucraftModMobEffects.GUARD.get()));
    }

}
