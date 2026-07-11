package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.procedures.GrabProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Lets the original JJC hard grab override and dismiss an active Toad trap. */
@Mixin(value = GrabProcedure.class, remap = false)
public abstract class GrabProcedureToadTrapMixin {
    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;m_6021_(DDD)V"), remap = false)
    private static void jjkbrp$breakToadTrapBeforeHardGrab(Entity victim, double x, double y, double z,
                                                            LevelAccessor world, Entity attacker) {
        if (victim instanceof LivingEntity living) {
            ToadCombatController.breakTrapForVictim(living);
        }
        victim.teleportTo(x, y, z);
    }
}
