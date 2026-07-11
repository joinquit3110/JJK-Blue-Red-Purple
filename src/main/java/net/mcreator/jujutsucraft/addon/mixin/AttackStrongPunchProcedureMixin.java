package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.procedures.AttackStrongPunchProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces only the final strong-punch hit, preserving the base move's cooldown/counter bookkeeping. */
@Mixin(value = AttackStrongPunchProcedure.class, remap = false)
public abstract class AttackStrongPunchProcedureMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$routeRiddenToadTongue(LevelAccessor world, double x, double y, double z,
                                                      Entity entity, CallbackInfo ci) {
        if (ToadCombatController.attackFromBaseProcedure(entity)) {
            ci.cancel();
        }
    }
}
