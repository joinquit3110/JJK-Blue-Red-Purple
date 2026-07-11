package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.ComboHandler;
import net.mcreator.jujutsucraft.procedures.AttackWeakSwordProcedure;
import net.mcreator.jujutsucraft.procedures.PlayAnimationProcedure;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Mirrors the punch physical-hit marker for the weak sword path. Weapon swings
 * use AttackWeakSwordProcedure instead of AttackWeakPunchProcedure, so the
 * RangeAttack confirm must be marked here for sneak+attack grab/beatdown routes.
 */
@Mixin(value = AttackWeakSwordProcedure.class, remap = false)
public class AttackWeakSwordProcedureMixin {

    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/PlayAnimationProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V"),
            remap = false)
    private static void jjkbrp$suppressBaseSwordAnimation(LevelAccessor world, Entity entity) {
        if (ComboHandler.shouldSuppressBasePhysicalAnimationForMartialAction(entity)) {
            return;
        }
        PlayAnimationProcedure.execute(world, entity);
    }

    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/RangeAttackProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V"),
            remap = false)
    private static void jjkbrp$markSwordPhysicalDuringDamageSweep(LevelAccessor world, double x, double y, double z,
                                                                   Entity entity) {
        if (entity == null || world == null || world.isClientSide()) {
            RangeAttackProcedure.execute(world, x, y, z, entity);
            return;
        }
        ComboHandler.markPhysicalAttackStart(world, entity);
        try {
            RangeAttackProcedure.execute(world, x, y, z, entity);
        } finally {
            ComboHandler.markPhysicalAttackEnd(entity);
        }
    }
}
