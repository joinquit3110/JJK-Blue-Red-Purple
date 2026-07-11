package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.NpcMartialProfile;
import net.mcreator.jujutsucraft.procedures.WhenBackStepProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WhenBackStepProcedure.class, remap = false)
public class WhenBackStepProcedureMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$suppressBackstepAgainstUncommittedTarget(Event event, LevelAccessor world,
            Entity entity, CallbackInfo ci) {
        if (world == null || entity == null || world.isClientSide()) {
            return;
        }
        if (NpcMartialProfile.shouldSuppressNpcDefenseActionAgainstTarget(entity)) {
            ci.cancel();
        }
    }
}
