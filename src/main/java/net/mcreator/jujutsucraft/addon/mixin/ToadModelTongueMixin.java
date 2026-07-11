package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.entity.toad.TongueEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.client.ToadFirstPersonView;
import net.mcreator.jujutsucraft.addon.tenshadows.net.ToadHeadAttackClientState;
import net.mcreator.jujutsucraft.addon.tenshadows.net.ToadHopAnimationClientState;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.mcreator.jujutsucraft.entity.model.ToadModel;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;

/** Hides the base tongue only while the addon renders its exact-range dynamic tongue. */
@Mixin(value = ToadModel.class, remap = false)
public abstract class ToadModelTongueMixin {
    private static final String[] FIRST_PERSON_HIDDEN_BONES = {
            "head1", "mouth1", "mouth2", "head2", "torso",
            "right_arm", "right_arm2", "left_arm", "left_arm2",
            "right_leg", "right_leg2", "left_leg", "left_leg2"
    };
    private static final String CLIENT_JUMP_START = "jjkbrp_ts_toad_client_jump_start";
    private static final String CLIENT_JUMP_FROZEN = "jjkbrp_ts_toad_client_jump_frozen";
    private static final double HOLD_FRAME_TICKS = 0.2083D * 20.0D;

    @Inject(method = "setCustomAnimations", at = @At("TAIL"), remap = false, require = 0)
    private void jjkbrp$hideFixedRideTongue(ToadEntity toad, long instanceId,
                                             AnimationState<ToadEntity> animationState,
                                             CallbackInfo ci) {
        CoreGeoBone tongue = ((ToadModel)(Object)this).getAnimationProcessor().getBone("tong");
        boolean dynamicTongue = toad != null && TongueEntity.hasDynamicTongueFor(toad);
        boolean localFirstPerson = toad != null && ToadFirstPersonView.hidesBody(toad);
        boolean tongueActive = toad != null
                && (toad.getEntityData().get(ToadEntity.SHOOT) || dynamicTongue);
        if (tongue != null) {
            // SHOOT is synced entity data; persistent ride/trap NBT is not available client-side.
            tongue.setHidden(tongueActive || localFirstPerson);
        }
        if (toad == null) {
            return;
        }
        setFirstPersonBodyHidden((ToadModel)(Object)this, localFirstPerson);
        playHeadOnlyTongueAttack(toad, instanceId);
        holdOriginalJumpMiddle(toad, instanceId, animationState.getAnimationTick());
        ToadModel model = (ToadModel)(Object)this;
        if (toad.getPassengers().isEmpty() && tongueActive) {
            applyHeldTrapMouth(model);
            return;
        }
    }

    private static void setFirstPersonBodyHidden(ToadModel model, boolean hidden) {
        for (String boneName : FIRST_PERSON_HIDDEN_BONES) {
            CoreGeoBone bone = model.getAnimationProcessor().getBone(boneName);
            if (bone != null) {
                bone.setHidden(hidden);
            }
        }
    }

    /** Layers JJC's original jaw clip over walk so attacks never replace the moving body. */
    private static void playHeadOnlyTongueAttack(ToadEntity toad, long instanceId) {
        ToadHeadAttackClientState.AttackPulse pulse = ToadHeadAttackClientState.consume(toad.getUUID());
        if (pulse == null) {
            return;
        }
        AnimationController<ToadEntity> attacking = toad.getAnimatableInstanceCache()
                .<ToadEntity>getManagerForId(instanceId).getAnimationControllers().get("attacking");
        if (attacking == null) {
            return;
        }
        attacking.forceAnimationReset();
        attacking.setAnimation(RawAnimation.begin().thenPlay(pulse.barrage() ? "attack" : "punch_right"));
    }

    /** Holds JJC's own walk clip at its spread-leg middle frame, then resumes it on landing. */
    private static void holdOriginalJumpMiddle(ToadEntity toad, long instanceId, double animationTick) {
        AnimationController<ToadEntity> procedure = toad.getAnimatableInstanceCache()
                .<ToadEntity>getManagerForId(instanceId).getAnimationControllers().get("procedure");
        if (procedure == null) {
            return;
        }
        CompoundTag data = toad.getPersistentData();
        if (!"walk".equals(toad.animationprocedure)) {
            data.remove(CLIENT_JUMP_START);
            data.remove(CLIENT_JUMP_FROZEN);
            Boolean phase = ToadHopAnimationClientState.phase(toad.getId());
            if (!toad.isAlive() || Boolean.FALSE.equals(phase)) {
                ToadHopAnimationClientState.clear(toad.getId());
            }
            return;
        }
        if (!data.contains(CLIENT_JUMP_START)) {
            data.putDouble(CLIENT_JUMP_START, animationTick);
        }
        Boolean synchronizedPhase = ToadHopAnimationClientState.phase(toad.getId());
        boolean airborne = synchronizedPhase != null
                ? synchronizedPhase
                : toad.level().noCollision(toad, toad.getBoundingBox().move(0.0D, -0.12D, 0.0D));
        double elapsed = animationTick - data.getDouble(CLIENT_JUMP_START);
        if (airborne && elapsed >= HOLD_FRAME_TICKS) {
            ((AnimationControllerAccessor)(Object)procedure)
                    .jjkbrp$setTickOffset(animationTick - HOLD_FRAME_TICKS);
            data.putBoolean(CLIENT_JUMP_FROZEN, true);
        } else if (!airborne && data.getBoolean(CLIENT_JUMP_FROZEN)) {
            data.remove(CLIENT_JUMP_FROZEN);
        }
    }

    private static void applyHeldTrapMouth(ToadModel model) {
        CoreGeoBone upper = model.getAnimationProcessor().getBone("head1");
        CoreGeoBone lower = model.getAnimationProcessor().getBone("head2");
        if (upper != null) {
            upper.setRotX((float)Math.toRadians(-10.0D));
        }
        if (lower != null) {
            lower.setRotX((float)Math.toRadians(20.0D));
        }
    }
}
