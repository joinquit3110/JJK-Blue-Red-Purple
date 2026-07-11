package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.procedures.EntityVectorProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Treats the original mod's explicit non-zero launch vectors as Toad-trap interrupts. */
@Mixin(value = EntityVectorProcedure.class, remap = false)
public abstract class EntityVectorProcedureToadTrapMixin {
    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void jjkbrp$breakToadTrapBeforeVector(Entity entity, double vx, double vy, double vz,
                                                          CallbackInfo ci) {
        if (entity instanceof LivingEntity living && vx * vx + vy * vy + vz * vz > 1.0E-6D) {
            ToadCombatController.breakTrapForVictim(living);
        }
    }
}
