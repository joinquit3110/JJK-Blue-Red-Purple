package net.mcreator.jujutsucraft.addon.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import net.mcreator.jujutsucraft.addon.ClientPacketHandler;
import net.mcreator.jujutsucraft.addon.combat.ComboState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class MartialFirstPersonModelVisibilityMixin<T extends LivingEntity> {
    @Unique private boolean jjkbrp$fpVisibilityActive;
    @Unique private boolean jjkbrp$headVisible;
    @Unique private boolean jjkbrp$hatVisible;
    @Unique private boolean jjkbrp$bodyVisible;
    @Unique private boolean jjkbrp$jacketVisible;
    @Unique private boolean jjkbrp$rightArmVisible;
    @Unique private boolean jjkbrp$rightSleeveVisible;
    @Unique private boolean jjkbrp$leftArmVisible;
    @Unique private boolean jjkbrp$leftSleeveVisible;
    @Unique private boolean jjkbrp$rightLegVisible;
    @Unique private boolean jjkbrp$rightPantsVisible;
    @Unique private boolean jjkbrp$leftLegVisible;
    @Unique private boolean jjkbrp$leftPantsVisible;

    @Inject(method = {"renderToBuffer", "m_7695_"}, at = @At("HEAD"), remap = false, require = 0)
    private void jjkbrp$hideBodyForMartialFirstPerson(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                                                      int packedOverlay, float red, float green, float blue,
                                                      float alpha, CallbackInfo ci) {
        if (!FirstPersonMode.isFirstPersonPass() || !jjkbrp$isMartialFirstPersonActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !(mc.player instanceof AbstractClientPlayer)) {
            return;
        }

        if (!((Object)this instanceof PlayerModel<?> model)) {
            return;
        }
        jjkbrp$capture(model);
        model.head.visible = false;
        model.hat.visible = false;
        model.body.visible = false;
        model.jacket.visible = false;
        model.rightLeg.visible = false;
        model.rightPants.visible = false;
        model.leftLeg.visible = false;
        model.leftPants.visible = false;
        model.rightArm.visible = jjkbrp$rightArmVisible;
        model.rightSleeve.visible = jjkbrp$rightSleeveVisible;
        model.leftArm.visible = jjkbrp$leftArmVisible;
        model.leftSleeve.visible = jjkbrp$leftSleeveVisible;
        jjkbrp$fpVisibilityActive = true;
    }

    @Inject(method = {"renderToBuffer", "m_7695_"}, at = @At("RETURN"), remap = false, require = 0)
    private void jjkbrp$restoreBodyAfterMartialFirstPerson(PoseStack poseStack, VertexConsumer buffer,
                                                           int packedLight, int packedOverlay, float red,
                                                           float green, float blue, float alpha, CallbackInfo ci) {
        if (!jjkbrp$fpVisibilityActive) {
            return;
        }
        if ((Object)this instanceof PlayerModel<?> model) {
            jjkbrp$restore(model);
        }
        jjkbrp$fpVisibilityActive = false;
    }

    @Unique
    private void jjkbrp$capture(PlayerModel<?> model) {
        jjkbrp$headVisible = jjkbrp$visible(model.head);
        jjkbrp$hatVisible = jjkbrp$visible(model.hat);
        jjkbrp$bodyVisible = jjkbrp$visible(model.body);
        jjkbrp$jacketVisible = jjkbrp$visible(model.jacket);
        jjkbrp$rightArmVisible = jjkbrp$visible(model.rightArm);
        jjkbrp$rightSleeveVisible = jjkbrp$visible(model.rightSleeve);
        jjkbrp$leftArmVisible = jjkbrp$visible(model.leftArm);
        jjkbrp$leftSleeveVisible = jjkbrp$visible(model.leftSleeve);
        jjkbrp$rightLegVisible = jjkbrp$visible(model.rightLeg);
        jjkbrp$rightPantsVisible = jjkbrp$visible(model.rightPants);
        jjkbrp$leftLegVisible = jjkbrp$visible(model.leftLeg);
        jjkbrp$leftPantsVisible = jjkbrp$visible(model.leftPants);
    }

    @Unique
    private void jjkbrp$restore(PlayerModel<?> model) {
        jjkbrp$setVisible(model.head, jjkbrp$headVisible);
        jjkbrp$setVisible(model.hat, jjkbrp$hatVisible);
        jjkbrp$setVisible(model.body, jjkbrp$bodyVisible);
        jjkbrp$setVisible(model.jacket, jjkbrp$jacketVisible);
        jjkbrp$setVisible(model.rightArm, jjkbrp$rightArmVisible);
        jjkbrp$setVisible(model.rightSleeve, jjkbrp$rightSleeveVisible);
        jjkbrp$setVisible(model.leftArm, jjkbrp$leftArmVisible);
        jjkbrp$setVisible(model.leftSleeve, jjkbrp$leftSleeveVisible);
        jjkbrp$setVisible(model.rightLeg, jjkbrp$rightLegVisible);
        jjkbrp$setVisible(model.rightPants, jjkbrp$rightPantsVisible);
        jjkbrp$setVisible(model.leftLeg, jjkbrp$leftLegVisible);
        jjkbrp$setVisible(model.leftPants, jjkbrp$leftPantsVisible);
    }

    @Unique
    private static boolean jjkbrp$visible(ModelPart part) {
        return part == null || part.visible;
    }

    @Unique
    private static void jjkbrp$setVisible(ModelPart part, boolean visible) {
        if (part != null) {
            part.visible = visible;
        }
    }

    @Unique
    private static boolean jjkbrp$isMartialFirstPersonActive() {
        if (!ClientPacketHandler.ClientMartialCache.isFresh(3500L)) {
            return false;
        }
        int state = ClientPacketHandler.ClientMartialCache.state;
        return state == ComboState.GRAB_STARTUP.ordinal()
                || state == ComboState.GRAB_HOLD.ordinal()
                || state == ComboState.GRAB_THROW.ordinal()
                || state == ComboState.BEATDOWN.ordinal()
                || state == ComboState.BEATDOWN_FINISHER.ordinal()
                || state == ComboState.COUNTER_BEATDOWN.ordinal()
                || ClientPacketHandler.ClientMartialCache.clashFresh();
    }
}
