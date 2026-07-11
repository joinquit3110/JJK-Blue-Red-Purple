package net.mcreator.jujutsucraft.addon.mixin;

import java.util.List;
import net.mcreator.jujutsucraft.addon.limb.JjcNpcLimbAllowlist;
import net.mcreator.jujutsucraft.addon.limb.LimbLossHandler;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.ReverseCursedTechniqueOnEffectActiveTickProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ReverseCursedTechniqueOnEffectActiveTickProcedure.class, remap = false)
public abstract class ReverseCursedTechniqueExternalRctLimbMixin {
    @Inject(method = "execute", at = @At("TAIL"), remap = false, require = 0)
    private static void jjkbrp$markExternalRctLimbHealing(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(world instanceof ServerLevel serverLevel) || !(entity instanceof LivingEntity healer)) {
            return;
        }
        if (!healer.getPersistentData().getBoolean("PRESS_M") || !ReverseCursedTechniqueExternalRctLimbMixin.jjkbrp$canOutputRct(healer)) {
            return;
        }
        double distance = Math.max(0.6D, healer.getBbWidth());
        Vec3 center = new Vec3(healer.getX() + healer.getLookAngle().x * distance,
                healer.getY() + healer.getBbHeight() * 0.9D + healer.getLookAngle().y * distance,
                healer.getZ() + healer.getLookAngle().z * distance);
        AABB bounds = new AABB(center, center).inflate(distance * 1.5D);
        MobEffect rct = (MobEffect)JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get();
        List<LivingEntity> targets = serverLevel.getEntitiesOfClass(LivingEntity.class, bounds, target ->
                target != null
                        && target != healer
                        && target.isAlive()
                        && !target.isRemoved()
                        && target.hasEffect(rct)
                        && (target instanceof Player || !JjcNpcLimbAllowlist.isCurseLike(target)));
        for (LivingEntity target : targets) {
            LimbLossHandler.markExternalRctHealing(target, healer);
        }
    }

    private static boolean jjkbrp$canOutputRct(LivingEntity entity) {
        return entity.getType().is(TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("jujutsucraft:can_use_reverse_cursed_technique_output")));
    }
}
