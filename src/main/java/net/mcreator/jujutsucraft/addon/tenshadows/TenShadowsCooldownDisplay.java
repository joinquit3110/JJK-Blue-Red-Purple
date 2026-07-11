package net.mcreator.jujutsucraft.addon.tenshadows;

import java.util.Arrays;
import net.mcreator.jujutsucraft.addon.tenshadows.net.TenShadowsClientState;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Maps the base Fushiguro wheel slots to the addon moves sharing that summon. */
public final class TenShadowsCooldownDisplay {
    private TenShadowsCooldownDisplay() {
    }

    public static Snapshot serverSnapshot(Entity entity, int selectId) {
        TenShadowsMove[] moves = movesForSelect(entity, selectId);
        int bestRemaining = 0;
        int bestMaximum = 0;
        for (TenShadowsMove move : moves) {
            int remaining = (int)Math.min(Integer.MAX_VALUE, TenShadowsCosts.remaining(entity, move));
            int maximum = TenShadowsRules.cooldown(entity, move);
            if (remaining > bestRemaining || remaining == bestRemaining && maximum > bestMaximum) {
                bestRemaining = remaining;
                bestMaximum = maximum;
            }
        }
        int sharedMaximum = TenShadowsCosts.maximumForSelect(entity, selectId);
        if (bestRemaining > 0 && sharedMaximum > 0) {
            bestMaximum = sharedMaximum;
        }
        return new Snapshot(bestRemaining, bestRemaining > 0 ? bestMaximum : 0);
    }

    public static int clientRemaining(Entity entity) {
        if (!isActiveTenShadows(entity) || !TenShadowsClientState.fresh()) {
            return 0;
        }
        int selectId = selectedId(entity);
        int remaining = 0;
        for (TenShadowsMove move : movesForSelect(entity, selectId)) {
            remaining = Math.max(remaining, TenShadowsClientState.remaining(move));
        }
        return remaining;
    }

    /** Matches JujutsuCraft's OCoolTimeSelectingProcedure display units exactly. */
    public static String formatForOriginalHud(int remainingTicks) {
        long display = Math.round(Math.ceil(Math.max(0, remainingTicks) * 0.1D));
        return display > 0L ? Long.toString(display) : "";
    }

    private static TenShadowsMove[] movesForSelect(Entity entity, int selectId) {
        return Arrays.stream(TenShadowsMove.values())
                .filter(move -> move.appliesToSelect(selectId))
                .toArray(TenShadowsMove[]::new);
    }

    private static boolean isActiveTenShadows(Entity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        JujutsucraftModVariables.PlayerVariables vars = player
                .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
        if (vars == null) {
            return false;
        }
        double active = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        return Math.round(active) == 6L;
    }

    private static int selectedId(Entity entity) {
        if (!(entity instanceof Player player)) {
            return -1;
        }
        JujutsucraftModVariables.PlayerVariables vars = player
                .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
        return vars == null ? -1 : (int)Math.round(vars.PlayerSelectCurseTechnique);
    }

    public record Snapshot(int remainingTicks, int maximumTicks) {
    }
}
