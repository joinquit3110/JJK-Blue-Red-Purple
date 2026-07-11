package net.mcreator.jujutsucraft.addon.mixin;

import javax.annotation.Nullable;
import net.mcreator.jujutsucraft.addon.combat.ComboHandler;
import net.mcreator.jujutsucraft.procedures.PlayAnimationIfPossibleProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PlayAnimationIfPossibleProcedure.class, remap = false)
public class PlayAnimationIfPossibleProcedureMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$suppressBaseStartAnimationDuringMartialLock(@Nullable Event event,
                                                                            LevelAccessor world,
                                                                            DamageSource damageSource,
                                                                            Entity entity,
                                                                            CallbackInfo ci) {
        if (entity == null || damageSource == null) {
            return;
        }
        if (!damageSource.is(ResourceKey.create(Registries.DAMAGE_TYPE,
                new ResourceLocation("jujutsucraft:start_animation")))) {
            return;
        }
        if (ComboHandler.shouldSuppressBasePhysicalAnimationForMartialAction(entity)
                || ComboHandler.shouldBlockPhysicalSkillUse(entity)) {
            if (event != null && event.isCancelable()) {
                event.setCanceled(true);
            }
            ci.cancel();
        }
    }
}
