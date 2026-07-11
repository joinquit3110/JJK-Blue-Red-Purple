package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.NpcCombatBrain;
import net.mcreator.jujutsucraft.procedures.LogicAttackTargetProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LogicAttackTargetProcedure.class, remap = false)
public class LogicAttackTargetProcedureMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$keepForcedHostileTarget(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Mob mob) {
            LivingEntity target = mob.getTarget();
            String targetUuid = entity.getPersistentData().getString("TARGET_UUID");
            if (target == entity || entity.getStringUUID().equals(targetUuid)) {
                mob.setTarget(null);
                entity.getPersistentData().remove("TARGET_UUID");
                entity.getPersistentData().putDouble("cnt_target", 0.0D);
                cir.setReturnValue(false);
                return;
            }
        }
        if (NpcCombatBrain.shouldPreserveForcedHostileTarget(entity)) {
            cir.setReturnValue(true);
        }
    }
}
