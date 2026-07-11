package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.NpcCombatBrain;
import net.mcreator.jujutsucraft.procedures.AIOkkotsuProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackTargetProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackTargetStartProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {
        AIOkkotsuProcedure.class,
        LogicAttackTargetProcedure.class,
        LogicAttackTargetStartProcedure.class
}, remap = false)
public class YutaAntiDefenseStorageAiFreezeMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$blockOkkotsuAiDuringAntiDefenseStorage(LevelAccessor world, double x, double y,
            double z, Entity entity, CallbackInfo ci) {
        if (NpcCombatBrain.freezeYutaAntiDefenseStorageAi(entity)) {
            ci.cancel();
        }
    }

    @Inject(method = "execute(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$blockYutaMeleeTargetDuringAntiDefenseStorage(Entity entity,
            CallbackInfoReturnable<Boolean> cir) {
        if (NpcCombatBrain.freezeYutaAntiDefenseStorageAi(entity)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$blockYutaTargetStartDuringAntiDefenseStorage(LevelAccessor world, Entity entity,
            CallbackInfoReturnable<Boolean> cir) {
        if (NpcCombatBrain.freezeYutaAntiDefenseStorageAi(entity)) {
            cir.setReturnValue(false);
        }
    }
}
