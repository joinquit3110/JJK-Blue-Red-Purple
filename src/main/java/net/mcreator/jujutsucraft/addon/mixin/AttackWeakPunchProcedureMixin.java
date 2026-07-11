package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.ComboHandler;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsAttackFallback;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.procedures.AttackWeakPunchProcedure;
import net.mcreator.jujutsucraft.procedures.PlayAnimationProcedure;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks into {@code AttackWeakPunchProcedure.execute()} to mark the current
 * physical punch. The actual combo advancement happens only after RangeAttack
 * confirms target.hurt(...) succeeded.
 */
@Mixin(value = AttackWeakPunchProcedure.class, remap = false)
public class AttackWeakPunchProcedureMixin {

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$routeRiddenToadTongue(LevelAccessor world, double x, double y, double z,
                                                      Entity entity, CallbackInfo ci) {
        if (TenShadowsAttackFallback.handleSweep(world, x, y, z, entity)) {
            ci.cancel();
            return;
        }
        if (ToadCombatController.attackFromBaseProcedure(entity)) {
            ci.cancel();
        }
    }

    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/PlayAnimationProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V"),
            remap = false)
    private static void jjkblueredpurple$suppressBasePhysicalAnimation(LevelAccessor world, Entity entity) {
        if (ComboHandler.shouldSuppressBasePhysicalAnimationForMartialAction(entity)) {
            return;
        }
        PlayAnimationProcedure.execute(world, entity);
    }

    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/RangeAttackProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V"),
            remap = false)
    private static void jjkbrp$markPhysicalOnlyDuringDamageSweep(LevelAccessor world, double x, double y, double z,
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
