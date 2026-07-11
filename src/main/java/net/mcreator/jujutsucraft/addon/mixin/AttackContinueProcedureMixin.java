package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.combat.ComboHandler;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadCombatController;
import net.mcreator.jujutsucraft.procedures.AttackContinueProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks into the OG {@code AttackContinueProcedure.execute()} to drive the
 * addon combo state machine every tick while the entity is in the combat loop.
 * Also intercepts the grab/beatdown transition when the player is crouching
 * during an active combo (shift + attack pattern from OG PRESS_Z).
 */
@Mixin(value = AttackContinueProcedure.class, remap = false)
public class AttackContinueProcedureMixin {

    /**
     * Runs at the head of the OG combat loop to tick the addon combo system
     * and intercept grab/beatdown inputs.
     */
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkblueredpurple$tickComboSystem(LevelAccessor world, double x, double y, double z,
                                                          Entity entity, CallbackInfo ci) {
        if (entity == null || world.isClientSide()) return;
        if (ToadCombatController.blockBarrageWhileCoolingDown(entity)) {
            ci.cancel();
            return;
        }
        if (AddonGameRules.addonEnabled(world) && AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)
                && ComboHandler.isBeatdownVictim(entity)) {
            if (entity instanceof LivingEntity living) {
                ComboHandler.shouldBlockPhysicalSkillUse(living);
            }
            ci.cancel();
            return;
        }
        if (!AddonGameRules.addonEnabled(world)) return;
        if (!AddonGameRules.enabled(world, AddonGameRules.COMBO_SYSTEM_ENABLED)) return;

        // Tick the combo state machine
        ComboHandler.tickCombo(world, entity);

        // Grab and beatdown transitions are confirmed from physical hits in
        // RangeAttackProcedureMixin, so crouch alone cannot trigger them.
    }
}
