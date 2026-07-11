package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.combat.ComboHandler;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsActivation;
import net.mcreator.jujutsucraft.addon.yuta.YutaCopyStore;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.KeyStartTechniqueOnKeyPressedProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value={KeyStartTechniqueOnKeyPressedProcedure.class}, remap=false)
public class KeyStartTechniqueOnKeyPressedProcedureMixin {
    @Inject(method={"execute"}, at={@At(value="HEAD")}, cancellable=true, remap=false)
    private static void jjkbrp$handleSkillUse(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (world.isClientSide() || !(entity instanceof ServerPlayer player)) {
            return;
        }
        TenShadowsActivation.captureShiftCast(player);
        if (ComboHandler.tryConfirmGrabHoldSkillInput(world, player)) {
            player.getPersistentData().putBoolean("PRESS_Z", false);
            ci.cancel();
            return;
        }
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(new JujutsucraftModVariables.PlayerVariables());
        if (AddonGameRules.yutaCopy(player) && YutaCopyStore.isActiveYuta(player) && YutaCopyStore.hasSelectedCopy(player)) {
            if (!YutaCopyStore.validateSelectedCopyAnchor(player, false)) {
                return;
            }
            player.getPersistentData().putBoolean("addon_bf_skill_use_charge_session", false);
            if (vars.use_mainSkill) {
                ci.cancel();
                return;
            }
            YutaCopyStore.activateSelected(player);
            ci.cancel();
            return;
        }
        if (jjkbrp$isOriginalAttack(vars)) {
            player.getPersistentData().putBoolean("addon_bf_skill_use_charge_session", true);
        }
    }

    private static boolean jjkbrp$isOriginalAttack(JujutsucraftModVariables.PlayerVariables vars) {
        return vars != null && (int)Math.round(vars.PlayerSelectCurseTechnique) == 0 && vars.PhysicalAttack;
    }

}
