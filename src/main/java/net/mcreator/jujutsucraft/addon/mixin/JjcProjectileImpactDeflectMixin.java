package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.GuardSystem;
import net.mcreator.jujutsucraft.entity.BulletBallProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletBloodProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletCannonProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletCursePowerProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletEyeEntity;
import net.mcreator.jujutsucraft.entity.BulletFlameProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletHumanProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletKitchenKnifeEntity;
import net.mcreator.jujutsucraft.entity.BulletKnifeEntity;
import net.mcreator.jujutsucraft.entity.BulletNailEntity;
import net.mcreator.jujutsucraft.entity.BulletPistolEntity;
import net.mcreator.jujutsucraft.entity.BulletSkeletonProjectileEntity;
import net.mcreator.jujutsucraft.entity.BulletSkullEntity;
import net.mcreator.jujutsucraft.entity.BulletToothEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {
        BulletBallProjectileEntity.class,
        BulletBloodProjectileEntity.class,
        BulletCannonProjectileEntity.class,
        BulletCursePowerProjectileEntity.class,
        BulletEyeEntity.class,
        BulletFlameProjectileEntity.class,
        BulletHumanProjectileEntity.class,
        BulletKitchenKnifeEntity.class,
        BulletKnifeEntity.class,
        BulletNailEntity.class,
        BulletPistolEntity.class,
        BulletSkeletonProjectileEntity.class,
        BulletSkullEntity.class,
        BulletToothEntity.class
}, remap = false)
public abstract class JjcProjectileImpactDeflectMixin {
    @Inject(method = "m_5790_", at = @At("HEAD"), cancellable = true, remap = false)
    private void jjkbrp$deflectBeforeJjcProjectileImpact(EntityHitResult hit, CallbackInfo ci) {
        if (hit == null) {
            return;
        }
        Entity target = hit.getEntity();
        if (target instanceof LivingEntity victim
                && GuardSystem.tryDeflectIncomingSkill(victim, (Entity) (Object) this)) {
            // The projectile has already been moved onto its new path. Skip only this stale collision frame;
            // the original Bullet* hit procedures consume/discard the projectile after a hit.
            ci.cancel();
        }
    }
}
