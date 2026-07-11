package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.piercingblood.PiercingBloodState;
import net.mcreator.jujutsucraft.procedures.DivergentFistProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {DivergentFistProcedure.class}, remap = false)
public class DivergentFistProcedureMixin {
    private static final int DIVERGENT_INSTANT_WINDOW_TICKS = 100;

    @Inject(method = {"execute"}, at = {@At(value = "HEAD")}, remap = false)
    private static void jjkbrp$markPiercingBloodInstantCharge(LevelAccessor world, double x, double y,
            double z, Entity entity, CallbackInfo ci) {
        if (world == null || world.isClientSide() || entity == null) {
            return;
        }
        PiercingBloodState.markDivergentInstantCharge(entity, DIVERGENT_INSTANT_WINDOW_TICKS);
    }
}
