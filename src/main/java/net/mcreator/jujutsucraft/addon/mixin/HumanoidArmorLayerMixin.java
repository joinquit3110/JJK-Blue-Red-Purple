package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.limb.ClientLimbCache;
import net.mcreator.jujutsucraft.addon.limb.LimbRegrowthClientState;
import net.mcreator.jujutsucraft.addon.limb.LimbState;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides armor/clothing model parts on limbs that are missing, regrowing, or still bare skin.
 *
 * <p>Vanilla armor is rendered by a separate model from the player body, so the limb system's body
 * visibility changes do not affect it. This mixin captures the rendered entity as each armor piece
 * begins rendering and, right after the armor model decides which parts are visible for a slot,
 * switches off the parts that belong to a lost or freshly regrown limb so floating sleeves/leggings
 * do not appear.</p>
 *
 * <p>Method targets use confirmed 1.20.1 SRG names: {@code renderArmorPiece} = {@code m_117118_},
 * {@code setPartVisibility} = {@code m_117125_}.</p>
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    /** Entity currently being rendered, captured so {@code setPartVisibility} can consult its limbs. */
    @Unique
    private LivingEntity jjkbrp$entity;

    /**
     * Captures the entity whose armor piece is about to render.
     */
    @Inject(method = {"renderArmorPiece", "m_117118_"}, at = @At("HEAD"), remap = false, require = 0)
    private void jjkbrp$captureEntity(PoseStack poseStack, MultiBufferSource buffer, LivingEntity entity, EquipmentSlot slot, int light, HumanoidModel<?> model, CallbackInfo ci) {
        this.jjkbrp$entity = entity;
    }

    /**
     * After vanilla sets which armor parts are visible for a slot, hides the parts whose limb is gone.
     */
    @Inject(method = {"setPartVisibility", "m_117125_"}, at = @At("TAIL"), remap = false, require = 0)
    private void jjkbrp$hideMissingLimbArmor(HumanoidModel<?> model, EquipmentSlot slot, CallbackInfo ci) {
        LivingEntity entity = this.jjkbrp$entity;
        if (entity == null) {
            return;
        }
        if (HumanoidArmorLayerMixin.jjkbrp$isMissing(entity, LimbType.HEAD)) {
            model.head.visible = false;
            model.hat.visible = false;
        }
        if (HumanoidArmorLayerMixin.jjkbrp$isMissing(entity, LimbType.BODY)) {
            model.body.visible = false;
        }
        if (HumanoidArmorLayerMixin.jjkbrp$isMissing(entity, LimbType.LEFT_ARM)) {
            model.leftArm.visible = false;
        }
        if (HumanoidArmorLayerMixin.jjkbrp$isMissing(entity, LimbType.RIGHT_ARM)) {
            model.rightArm.visible = false;
        }
        if (HumanoidArmorLayerMixin.jjkbrp$isMissing(entity, LimbType.LEFT_LEG)) {
            model.leftLeg.visible = false;
        }
        if (HumanoidArmorLayerMixin.jjkbrp$isMissing(entity, LimbType.RIGHT_LEG)) {
            model.rightLeg.visible = false;
        }
    }

    /**
     * Determines whether a limb's clothing/armor should currently be hidden.
     *
     * @param entity rendered entity
     * @param type limb being checked
     * @return {@code true} when the limb is severed, reversing, or in the post-regrowth bare-skin window
     */
    @Unique
    private static boolean jjkbrp$isMissing(LivingEntity entity, LimbType type) {
        if (entity instanceof Player && LimbRegrowthClientState.isInClothingDelay(entity.getId(), type)) {
            return true;
        }
        ClientLimbCache.EntityLimbSnapshot snapshot = ClientLimbCache.get(entity.getId());
        if (snapshot == null) {
            return false;
        }
        LimbState state = snapshot.getState(type);
        return state == LimbState.SEVERED || state == LimbState.REVERSING;
    }
}
