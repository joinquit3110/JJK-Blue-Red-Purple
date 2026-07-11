package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.yuta.RikaCursedToolStorage;
import net.mcreator.jujutsucraft.procedures.AIRikaProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAIProcedure;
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
        LogicAIProcedure.class,
        LogicAttackTargetProcedure.class,
        LogicAttackTargetStartProcedure.class,
        AIRikaProcedure.class
}, remap = false)
public class RikaStorageAiFreezeMixin {
    @Inject(method = "execute(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$blockSimpleRikaAiWhenStorageFrozen(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (RikaCursedToolStorage.shouldFreezeStorageAi(entity)) {
            RikaCursedToolStorage.freezeOpenStorageRika(entity);
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$blockTargetStartWhenStorageFrozen(LevelAccessor world, Entity entity,
            CallbackInfoReturnable<Boolean> cir) {
        if (RikaCursedToolStorage.shouldFreezeStorageAi(entity)) {
            RikaCursedToolStorage.freezeOpenStorageRika(entity);
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$blockRikaProcedureWhenStorageFrozen(LevelAccessor world, double x, double y,
            double z, Entity entity, CallbackInfo ci) {
        if (RikaCursedToolStorage.shouldFreezeStorageAi(entity)) {
            RikaCursedToolStorage.freezeOpenStorageRika(entity);
            ci.cancel();
        }
    }
}
