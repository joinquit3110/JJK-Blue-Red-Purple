package net.mcreator.jujutsucraft.addon.tenshadows;

import java.util.ArrayList;
import java.util.List;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.minecraft.server.level.ServerPlayer;

public final class TenShadowsWheel {
    public static final double STANCE = -21001.0D;
    public static final double TARGET = -21002.0D;

    private TenShadowsWheel() {
    }

    public static boolean isEntry(double id) {
        return id == STANCE || id == TARGET;
    }

    public static List<ModNetworking.WheelTechniqueEntry> page(ServerPlayer player) {
        boolean offensive = TenShadowsTargeting.offensive(player);
        boolean hasSelection = TenShadowsTargeting.hasSelection(player);
        boolean targetingActive = hasSelection || TenShadowsTargeting.isAiming(player);
        List<ModNetworking.WheelTechniqueEntry> entries = new ArrayList<>();
        if (TenShadowsRules.enabled(player, TenShadowsRules.STANCE)) {
            entries.add(new ModNetworking.WheelTechniqueEntry(STANCE,
                    offensive ? "Stance: Offensive" : "Stance: Defensive", 0.0D, 0.0D,
                    offensive ? 0xFFE74444 : 0xFF398BFF, true, false, -1, 0.0D, 0, 0));
        }
        if (TenShadowsRules.enabled(player, TenShadowsRules.TARGETING)) {
            entries.add(new ModNetworking.WheelTechniqueEntry(TARGET,
                    targetingActive ? "Cancel" : "Target", 0.0D, 0.0D,
                    targetingActive ? 0xFFFFA52F : 0xFFEF3D45, true, false, -1, 0.0D, 0, 0));
        }
        return entries;
    }

    public static void handle(ServerPlayer player, double entry) {
        if (player == null) {
            return;
        }
        if (entry == STANCE) {
            TenShadowsTargeting.toggleStance(player);
        } else if (entry == TARGET) {
            if (TenShadowsTargeting.hasSelection(player)) {
                TenShadowsTargeting.clearSelection(player, true);
            } else if (TenShadowsTargeting.isAiming(player)) {
                TenShadowsTargeting.cancelAim(player, true);
            } else {
                TenShadowsTargeting.beginAim(player, TenShadowsTargeting.AIM_SELECT);
            }
        }
    }
}
