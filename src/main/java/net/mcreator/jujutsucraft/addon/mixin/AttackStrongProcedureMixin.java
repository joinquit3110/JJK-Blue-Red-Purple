package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.ComboHandler;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.procedures.AttackStrongProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AttackStrongProcedure.class, remap = false)
public class AttackStrongProcedureMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkblueredpurple$cancelExternalPhysicalDuringBeatdown(LevelAccessor world, double x, double y, double z,
                                                                               Entity entity, CallbackInfo ci) {
        if (ComboHandler.shouldBlockExternalPhysicalAttack(entity)) {
            ci.cancel();
            return;
        }
        if (ToadCombatController.captureBaseAttackEligibility(entity)) {
            ci.cancel();
        }
    }

    @Inject(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/LogicRifleProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)Z"),
            cancellable = true, remap = false)
    private static void jjkbrp$routeRiddenToadAfterBaseBookkeeping(LevelAccessor world, double x, double y,
                                                                    double z, Entity entity, CallbackInfo ci) {
        if (ToadCombatController.attackFromBaseProcedure(entity)) {
            ci.cancel();
        }
    }

}
