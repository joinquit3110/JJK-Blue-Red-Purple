package net.mcreator.jujutsucraft.addon.mixin;

import net.minecraft.client.model.geom.ModelPart;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.ElephantVisualState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds a readable fall, brace, and impact pose to tagged original Max Elephant models. */
@Mixin(targets = "net.mcreator.jujutsucraft.client.model.ModelMaxElephant", remap = false)
public abstract class MaxElephantModelVariantMixin {
    @Shadow @Final public ModelPart Head;
    @Shadow @Final public ModelPart Body;
    @Shadow @Final public ModelPart RL_F;
    @Shadow @Final public ModelPart LL_F;
    @Shadow @Final public ModelPart RL_B;
    @Shadow @Final public ModelPart LL_B;

    @Inject(method = "m_6973_", at = @At("TAIL"), remap = false, require = 0)
    private void jjkbrp$animateVariant(Entity entity, float limbSwing, float limbSwingAmount,
                                       float ageInTicks, float netHeadYaw, float headPitch,
                                       CallbackInfo ci) {
        if (entity == null) {
            return;
        }
        if (!(entity instanceof ElephantVisualState visual)) {
            return;
        }
        int mode = visual.jjkbrp$getMode();
        if (mode == 0) {
            return;
        }
        boolean landed = visual.jjkbrp$hasLanded();
        if (!landed) {
            float wind = Mth.sin(ageInTicks * 0.42F) * 0.075F;
            Body.xRot = mode == 1 ? 0.12F : -0.22F;
            Body.zRot = wind * 0.45F;
            Head.xRot = mode == 1 ? -0.18F : 0.28F;
            Head.zRot = -wind;
            RL_F.xRot = -0.62F + wind;
            LL_F.xRot = -0.48F - wind;
            RL_B.xRot = 0.48F - wind;
            LL_B.xRot = 0.62F + wind;
            RL_F.zRot = -0.08F;
            LL_F.zRot = 0.08F;
            RL_B.zRot = -0.06F;
            LL_B.zRot = 0.06F;
            return;
        }

        int impactAge = visual.jjkbrp$getLandedAge();
        float recovery = Mth.clamp(impactAge / 10.0F, 0.0F, 1.0F);
        float crush = 1.0F - recovery;
        Body.xRot = 0.24F * crush;
        Head.xRot = -0.34F * crush;
        RL_F.xRot = 0.58F * crush;
        LL_F.xRot = 0.58F * crush;
        RL_B.xRot = -0.42F * crush;
        LL_B.xRot = -0.42F * crush;
        RL_F.zRot = -0.14F * crush;
        LL_F.zRot = 0.14F * crush;
        RL_B.zRot = -0.1F * crush;
        LL_B.zRot = 0.1F * crush;
    }
}
