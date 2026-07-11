package net.mcreator.jujutsucraft.addon.mixin;

import java.util.UUID;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.yuta.YutaCopyStore;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsSelectionUi;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value={KeyChangeTechniqueOnKeyPressedProcedure.class}, remap=false)
public class KeyChangeTechniqueOnKeyPressedProcedureMixin {
    @Unique
    private static final ThreadLocal<ChangeState> JJKBRP$YUTA_COPY_CHANGE_STATE = new ThreadLocal<>();

    @Inject(method={"execute"}, at={@At(value="HEAD")}, remap=false)
    private static void jjkbrp$captureYutaCopySelection(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        JJKBRP$YUTA_COPY_CHANGE_STATE.remove();
        if (world.isClientSide() || !(entity instanceof ServerPlayer player)) {
            return;
        }
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(new JujutsucraftModVariables.PlayerVariables());
        if (vars.noChangeTechnique) {
            return;
        }
        if (AddonGameRules.yutaCopy(player) && YutaCopyStore.isActiveYuta(player) && YutaCopyStore.hasSelectedCopy(player)) {
            JJKBRP$YUTA_COPY_CHANGE_STATE.set(new ChangeState(player.getUUID(), vars.PlayerSelectCurseTechnique));
        }
    }

    @Inject(method={"execute"}, at={@At(value="RETURN")}, remap=false)
    private static void jjkbrp$clearYutaCopySelectionAfterManualChange(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        ChangeState state = JJKBRP$YUTA_COPY_CHANGE_STATE.get();
        JJKBRP$YUTA_COPY_CHANGE_STATE.remove();
        if (state == null || world.isClientSide() || !(entity instanceof ServerPlayer player) || !state.playerId().equals(player.getUUID())) {
            return;
        }
        if (!AddonGameRules.yutaCopy(player) || !YutaCopyStore.isActiveYuta(player) || !YutaCopyStore.hasSelectedCopy(player)) {
            return;
        }
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(new JujutsucraftModVariables.PlayerVariables());
        if (vars.noChangeTechnique || Math.abs(vars.PlayerSelectCurseTechnique - state.selectId()) <= 0.001D) {
            return;
        }
        YutaCopyStore.clearSelection(player);
        player.getPersistentData().putBoolean("addon_bf_skill_use_charge_session", false);
    }

    @Inject(method={"execute"}, at={@At(value="RETURN")}, remap=false)
    private static void jjkbrp$fixTenShadowsElephantVariantLabel(LevelAccessor world, double x, double y,
            double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof net.minecraft.world.entity.player.Player player)) {
            return;
        }
        TenShadowsSelectionUi.update(player);
    }

    private record ChangeState(UUID playerId, double selectId) {
    }
}
