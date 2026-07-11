package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.procedures.AIToadProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prevents the base per-tick procedure from moving or attacking with trap-only Toads. */
@Mixin(value = AIToadProcedure.class, remap = false)
public abstract class AIToadProcedureMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$freezeTrapToad(LevelAccessor world, double x, double y, double z,
                                               Entity entity, CallbackInfo ci) {
        if (ToadCombatController.isTrapToad(entity)) {
            ci.cancel();
        }
    }
}
