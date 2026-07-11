package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.AddonGlowManager;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.combat.ComboConstants;
import net.mcreator.jujutsucraft.addon.combat.CombatFeelConfig;
import net.mcreator.jujutsucraft.addon.combat.GuardSystem;
import net.mcreator.jujutsucraft.addon.combat.MartialSkills;
import net.mcreator.jujutsucraft.addon.combat.NpcMartialProfile;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.PlayAnimationProcedure;
import net.mcreator.jujutsucraft.procedures.StartGuardProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = StartGuardProcedure.class, remap = false)
public class StartGuardProcedureMixin {
    private static final int BASE_GUARD_COOLDOWN_TICKS = 80;
    private static final int MIN_REFINED_GUARD_COOLDOWN_TICKS = 40;

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkblueredpurple$blockGuardSpam(LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (world == null || entity == null || world.isClientSide()) return;
        if (!(entity instanceof LivingEntity living)) return;
        if (NpcMartialProfile.shouldSuppressNpcDefenseActionAgainstTarget(entity)) {
            ci.cancel();
            return;
        }
        MobEffect guardCooldown = (MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_GUARD.get();
        if (guardCooldown != null && living.hasEffect(guardCooldown)) {
            ci.cancel();
        }
    }

    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/mcreator/jujutsucraft/procedures/PlayAnimationProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V"),
            remap = false)
    private static void jjkblueredpurple$suppressBaseGuardAnimation(LevelAccessor world, Entity entity) {
        if (GuardSystem.shouldSuppressBaseGuardAnimation(entity)) {
            return;
        }
        PlayAnimationProcedure.execute(world, entity);
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void jjkblueredpurple$refineGuard(LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (world == null || entity == null || world.isClientSide()) return;
        if (!(entity instanceof LivingEntity living)) return;

        MobEffect guardEffect = (MobEffect) JujutsucraftModMobEffects.GUARD.get();
        boolean nowGuarding = (guardEffect != null && living.hasEffect(guardEffect))
                || living.getPersistentData().getBoolean("guard");
        boolean wasGuarding = living.getPersistentData().getBoolean("jjkbrp_guard_was_active");
        living.getPersistentData().putBoolean("jjkbrp_guard_was_active", nowGuarding);
        // Rising-edge ONLY: the base mod (PlayerTickEvent2Procedure) re-runs StartGuardProcedure every tick
        // the player holds sneak, so resetting/removing the guard-start tick each tick collapsed the
        // perfect-block / parry timing window to a 1-tick fluke (the "perfect guard doesn't work" bug).
        // Record the start tick only when the guard first becomes active so the timing window is measured
        // from the actual guard start.
        if (nowGuarding && !wasGuarding) {
            living.getPersistentData().putLong(ComboConstants.KEY_GUARD_START_TICK, living.tickCount);
            // Visual cue for the perfect-block / parry window: glow for exactly the perfect-window length so
            // the player can SEE the timing window at the start of a (held or tapped) guard. This is purely
            // visual - it does NOT set the dodge i-frame, so parry / counter / deflect still resolve normally
            // at LivingHurtEvent.
            //
            // IMPORTANT: derive the glow length from the SAME source as GuardSystem.handleGuardedHit
            // (GuardSystem.guardProfile -> perfectWindowTicks, which honours the configurable
            // CombatFeelConfig guard window) instead of the hardcoded MartialSkills constant. Otherwise a
            // config window shorter than the constant made the glow outlast the real perfect window, so the
            // player saw the glow but still took damage on the tail ticks.
            if (living.getPersistentData().getInt(ComboConstants.KEY_HIT_COUNT) >= 1) {
                int perfectWindow = Math.max(1, GuardSystem.guardProfile(living,
                        CombatFeelConfig.snapshot(living).guard()).perfectWindowTicks());
                AddonGlowManager.applyPerfectDefenseGlow(living, perfectWindow);
            }
        }

        // Guard_Branch refinement - revive the Guard Cooldown Reduction skill.
        // The base mod (StartGuardProcedure) applies COOLDOWN_TIME_GUARD(40t). The addon raises that base
        // cooldown so shift-guard cannot be spammed, then lets Guard Refinement shave it down to a floor.
        //
        // The old code also had to fight the base mod re-applying this every 2 ticks
        // while the player holds sneak), right before this mixin executes. The old code shrank the cooldown
        // only AFTER an early-return that fired whenever a cooldown was present - which is always - so the
        // skill was effectively dead. Re-shrink it on every run instead so the reduction actually sticks
        // (while held it pins the cooldown at the reduced value; on release it counts down from there).
        // The guard-duration extension + amplifier-forcing were dropped: the perfect window is already
        // widened by perfectBlockWindow(level), and extending the GUARD effect delayed the rising-edge reset.
        int reduction = AddonGameRules.enabled(world, AddonGameRules.COMBAT_TRAINING_ENABLED)
                ? MartialSkills.guardCooldownReduction(entity) : 0;
        MobEffect guardCooldown = (MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_GUARD.get();
        MobEffectInstance cooldownNow = living.getEffect(guardCooldown);
        if (cooldownNow == null) return;
        int refinedCooldown = Math.max(MIN_REFINED_GUARD_COOLDOWN_TICKS, BASE_GUARD_COOLDOWN_TICKS - reduction);
        if (cooldownNow.getDuration() == refinedCooldown) return;
        living.removeEffect(guardCooldown);
        living.addEffect(new MobEffectInstance(guardCooldown, refinedCooldown, cooldownNow.getAmplifier(), false, false));
        if (living instanceof ServerPlayer player) {
            ModNetworking.sendCooldownSync(player);
            ModNetworking.sendMartialSync(player);
        }
    }
}
