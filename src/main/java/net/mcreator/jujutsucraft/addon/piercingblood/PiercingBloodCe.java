package net.mcreator.jujutsucraft.addon.piercingblood;

import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

final class PiercingBloodCe {

    private static final double EPSILON = 1.0E-6D;
    private static final String FAIL_MESSAGE_TICK_KEY = "jjkbrp_pb_ce_fail_message_tick";

    private PiercingBloodCe() {
    }

    static double rampedCostPerTick(double maxCePerSecond, double progress, int convergenceFocus,
                                    PiercingBloodConfig cfg) {
        if (maxCePerSecond <= 0.0D) {
            return 0.0D;
        }
        double clampedProgress = Math.max(0.0D, Math.min(1.0D, progress));
        double cost = maxCePerSecond / 20.0D * clampedProgress;
        if (convergenceFocus > 0 && cfg != null) {
            cost *= Math.max(0.0D, Math.min(1.0D, cfg.convergenceCostMultiplier()));
        }
        return cost;
    }

    static boolean spend(Entity caster, double amount) {
        if (amount <= EPSILON || !(caster instanceof Player player) || player.isCreative()) {
            return true;
        }

        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
        if (vars == null) {
            return false;
        }
        double current = vars.PlayerCursePower + vars.PlayerCursePowerChange;
        if (current + EPSILON < amount) {
            notifyInsufficientCe(player);
            return false;
        }
        vars.PlayerCursePowerChange -= amount;
        vars.syncPlayerVariables(player);
        return true;
    }

    private static void notifyInsufficientCe(Player player) {
        if (player == null || player.level() == null) {
            return;
        }
        long now = player.level().getGameTime();
        long last = player.getPersistentData().getLong(FAIL_MESSAGE_TICK_KEY);
        if (now - last < 20L) {
            return;
        }
        player.getPersistentData().putLong(FAIL_MESSAGE_TICK_KEY, now);
        player.displayClientMessage(Component.translatable("jujutsu.message.dont_use"), true);
    }
}
