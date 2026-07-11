package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsActivation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = {
        "net.mcreator.jujutsucraft.procedures.SummonDivineDogProcedure",
        "net.mcreator.jujutsucraft.procedures.SummonGreatSerpentProcedure",
        "net.mcreator.jujutsucraft.procedures.SummonToadProcedure",
        "net.mcreator.jujutsucraft.procedures.SummonMaxElephantProcedure",
        "net.mcreator.jujutsucraft.procedures.SummonRabbitEscapeProcedure",
        "net.mcreator.jujutsucraft.procedures.SummonPiercingOxProcedure"
}, remap = false)
public abstract class TenShadowsSummonMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private static void jjkbrp$intercept(LevelAccessor world, double x, double y, double z,
                                         Entity entity, CallbackInfo callback) {
        if (TenShadowsActivation.intercept(world, entity)) {
            callback.cancel();
        }
    }
}
