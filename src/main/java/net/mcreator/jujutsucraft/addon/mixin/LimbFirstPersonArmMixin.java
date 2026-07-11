package net.mcreator.jujutsucraft.addon.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.mcreator.jujutsucraft.addon.limb.ClientLimbCache;
import net.mcreator.jujutsucraft.addon.limb.LimbRegrowthClientState;
import net.mcreator.jujutsucraft.addon.limb.LimbRegrowthLayer;
import net.mcreator.jujutsucraft.addon.limb.LimbState;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Draws the local player's regrowing/severed arm tissue in <em>first person</em>, arm-only.
 *
 * <p>The vanilla first-person empty-hand arm is rendered by
 * {@code ItemInHandRenderer.renderPlayerArm} ({@code m_109346_}), which positions the pose stack for
 * the hand and then calls {@code PlayerRenderer.renderRightHand}/{@code renderLeftHand}. This mixin
 * redirects those two calls: at that point the pose stack is already fully positioned exactly where
 * the vanilla arm would draw, so we can render the same tissue stack the third-person
 * {@link LimbRegrowthLayer} draws &mdash; only for the affected arm, with no change to the rest of the
 * view.</p>
 *
 * <ul>
 *   <li>Arm intact &rarr; vanilla arm renders unchanged.</li>
 *   <li>Arm severed &rarr; the call is skipped, so the arm disappears (blood particles are emitted
 *       separately in the world).</li>
 *   <li>Arm reversing / post-regrowth bare-skin window &rarr; the bone/muscle/flesh/skin tissue is
 *       drawn on the posed first-person arm part, matching third person.</li>
 * </ul>
 *
 * <p>Both an official-name (dev) and an SRG-name (reobf/runtime) redirect are supplied per hand, each
 * with {@code require = 0}, so exactly one matches in each environment.</p>
 */
@Mixin(ItemInHandRenderer.class)
public abstract class LimbFirstPersonArmMixin {

    // ===== RIGHT HAND =====

    @Redirect(method = "renderPlayerArm",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/player/PlayerRenderer;renderRightHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;)V"),
            remap = false, require = 0)
    private void jjkbrp$limbRightHandDev(PlayerRenderer renderer, PoseStack poseStack, MultiBufferSource buffer,
                                         int light, AbstractClientPlayer player) {
        if (!jjkbrp$renderLimbArm(renderer, poseStack, buffer, light, player, HumanoidArm.RIGHT)) {
            renderer.renderRightHand(poseStack, buffer, light, player);
        }
    }

    @Redirect(method = "m_109346_",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/player/PlayerRenderer;m_117770_(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;)V"),
            remap = false, require = 0)
    private void jjkbrp$limbRightHandSrg(PlayerRenderer renderer, PoseStack poseStack, MultiBufferSource buffer,
                                         int light, AbstractClientPlayer player) {
        if (!jjkbrp$renderLimbArm(renderer, poseStack, buffer, light, player, HumanoidArm.RIGHT)) {
            renderer.renderRightHand(poseStack, buffer, light, player);
        }
    }

    // ===== LEFT HAND =====

    @Redirect(method = "renderPlayerArm",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/player/PlayerRenderer;renderLeftHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;)V"),
            remap = false, require = 0)
    private void jjkbrp$limbLeftHandDev(PlayerRenderer renderer, PoseStack poseStack, MultiBufferSource buffer,
                                        int light, AbstractClientPlayer player) {
        if (!jjkbrp$renderLimbArm(renderer, poseStack, buffer, light, player, HumanoidArm.LEFT)) {
            renderer.renderLeftHand(poseStack, buffer, light, player);
        }
    }

    @Redirect(method = "m_109346_",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/player/PlayerRenderer;m_117813_(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;)V"),
            remap = false, require = 0)
    private void jjkbrp$limbLeftHandSrg(PlayerRenderer renderer, PoseStack poseStack, MultiBufferSource buffer,
                                        int light, AbstractClientPlayer player) {
        if (!jjkbrp$renderLimbArm(renderer, poseStack, buffer, light, player, HumanoidArm.LEFT)) {
            renderer.renderLeftHand(poseStack, buffer, light, player);
        }
    }

    /**
     * Renders the first-person arm regrowth tissue, or signals that the vanilla arm should be skipped.
     *
     * @param renderer the player renderer whose model supplies the arm part
     * @param poseStack pose stack, already positioned for the first-person arm
     * @param buffer buffer source for drawing
     * @param light packed light value
     * @param player the local player
     * @param arm which arm is being rendered
     * @return {@code true} if this method fully handled the arm (vanilla arm must be skipped);
     *         {@code false} to let the vanilla arm render normally
     */
    @Unique
    private boolean jjkbrp$renderLimbArm(PlayerRenderer renderer, PoseStack poseStack, MultiBufferSource buffer,
                                         int light, AbstractClientPlayer player, HumanoidArm arm) {
        LimbType type = arm == HumanoidArm.RIGHT ? LimbType.RIGHT_ARM : LimbType.LEFT_ARM;
        int id = player.getId();
        ClientLimbCache.EntityLimbSnapshot snapshot = ClientLimbCache.get(id);
        LimbState state = snapshot != null ? snapshot.getState(type) : LimbState.INTACT;
        boolean reversing = state == LimbState.REVERSING;
        boolean severed = state == LimbState.SEVERED;
        boolean clothingDelay = LimbRegrowthClientState.isInClothingDelay(id, type);
        if (!reversing && !severed && !clothingDelay) {
            // Arm is normal: render the vanilla first-person arm.
            return false;
        }
        if (severed) {
            // Arm is gone: skip the vanilla arm entirely. Blood particles are emitted in the world.
            return true;
        }
        // Reversing or in the post-regrowth bare-skin window: draw the tissue stack on the posed arm,
        // mirroring the setup PlayerRenderer.renderHand performs before drawing the vanilla arm.
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        model.attackTime = 0.0f;
        model.crouching = false;
        model.swimAmount = 0.0f;
        model.setupAnim(player, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        ModelPart armPart = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        armPart.xRot = 0.0f;
        float progress = reversing && snapshot != null ? snapshot.getRegenProgress(type) : 1.0f;
        LimbRegrowthLayer.renderArmRegrowth(poseStack, buffer, light, armPart, type, id, progress, reversing,
                player.getSkinTextureLocation());
        return true;
    }
}
