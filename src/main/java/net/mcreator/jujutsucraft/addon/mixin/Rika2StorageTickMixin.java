package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.yuta.RikaCursedToolStorage;
import net.mcreator.jujutsucraft.entity.Rika2Entity;
import net.mcreator.jujutsucraft.procedures.AIRikaProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Rika2Entity.class, remap = false)
public class Rika2StorageTickMixin {
    @Redirect(method = "m_6075_", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/AIRikaProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            remap = false), remap = false)
    private void jjkbrp$skipRikaAiDuringStorage(LevelAccessor world, double x, double y, double z, Entity entity) {
        if (RikaCursedToolStorage.freezeOpenStorageRika(entity)) {
            return;
        }
        AIRikaProcedure.execute(world, x, y, z, entity);
    }

    @Inject(method = "m_6075_", at = @At("TAIL"), remap = false)
    private void jjkbrp$enforceStorageFreezeAfterTick(CallbackInfo ci) {
        RikaCursedToolStorage.freezeOpenStorageRika((Entity)(Object)this);
    }
}
