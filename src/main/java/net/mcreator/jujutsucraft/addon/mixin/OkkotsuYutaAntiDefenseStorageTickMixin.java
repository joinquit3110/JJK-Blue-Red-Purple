package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.NpcCombatBrain;
import net.mcreator.jujutsucraft.entity.OkkotsuYutaCullingGameEntity;
import net.mcreator.jujutsucraft.entity.OkkotsuYutaEntity;
import net.mcreator.jujutsucraft.procedures.AIOkkotsuProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {
        OkkotsuYutaEntity.class,
        OkkotsuYutaCullingGameEntity.class
}, remap = false)
public class OkkotsuYutaAntiDefenseStorageTickMixin {
    @Redirect(method = "m_6075_", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/AIOkkotsuProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            remap = false), remap = false)
    private void jjkbrp$skipOkkotsuAiDuringAntiDefenseStorage(LevelAccessor world, double x, double y, double z,
            Entity entity) {
        if (NpcCombatBrain.freezeYutaAntiDefenseStorageAi(entity)) {
            return;
        }
        AIOkkotsuProcedure.execute(world, x, y, z, entity);
    }

    @Inject(method = "m_6075_", at = @At("TAIL"), remap = false)
    private void jjkbrp$enforceAntiDefenseStoragePoseAfterTick(CallbackInfo ci) {
        NpcCombatBrain.freezeYutaAntiDefenseStorageAi((Entity)(Object)this);
    }
}
