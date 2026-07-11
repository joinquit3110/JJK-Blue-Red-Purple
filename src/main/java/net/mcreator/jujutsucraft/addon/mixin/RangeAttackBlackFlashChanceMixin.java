package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.BlueRedPurpleNukeMod;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Wires the base-mod normal-attack Black Flash roll to the addon's live, HUD-displayed chance.
 *
 * <p>{@code RangeAttackProcedure.execute()} rolls Black Flash with a flat constant
 * ({@code Math.random() > 0.998}). On its own that ignores the bonus-scaled chance the addon shows on
 * the HUD ({@code addon_bf_chance}, built from Zone/combat/domain/HP and capped at 2.5%/5%), so raising
 * the displayed percent never changed how often normal attacks landed a Black Flash.</p>
 *
 * <p>The base procedure performs that roll several times based on Zone, Deep Concentration, Yuji
 * identity, HP, and {@code cnt6}. This mixin converts the HUD chance into a per-roll threshold whose
 * combined loop probability is exactly the displayed probability. Mobs and entities without a computed
 * player chance keep the original addon default so their behavior is unchanged.</p>
 */
// Binds this addon mixin to the original target class so only the selected procedure or entity behavior is altered.
@Mixin(value={RangeAttackProcedure.class}, remap=false)
public class RangeAttackBlackFlashChanceMixin {
    /** Default rarer threshold used when no live per-entity chance is available (e.g. mobs). */
    private static final double DEFAULT_THRESHOLD = 0.9988;

    /**
     * Replaces the base Black Flash probability constant with the live, HUD-accurate chance.
     *
     * <p>The enclosing method parameters {@code (world, entity)} are captured so the threshold can be
     * computed from the attacking entity.</p>
     *
     * @param original the original constant value being modified
     * @param world the level the procedure is running in
     * @param x procedure x coordinate (unused, present to match the target signature)
     * @param y procedure y coordinate (unused, present to match the target signature)
     * @param z procedure z coordinate (unused, present to match the target signature)
     * @param entity the attacking entity
     * @return a comparison threshold such that {@code Math.random() > threshold} matches the intended chance
     */
    @ModifyConstant(method={"execute"}, constant={@Constant(doubleValue=0.998)}, remap=false)
    private static double jjkblueredpurple$bfRollChance(double original, LevelAccessor world, double x, double y, double z, Entity entity) {
        if (entity instanceof Player && AddonGameRules.blackFlash(entity)) {
            if (entity instanceof ServerPlayer serverPlayer && !BlueRedPurpleNukeMod.canUseBlackFlash(serverPlayer)) {
                return 1.0D;
            }
            CompoundTag data = entity.getPersistentData();
            if (data.getBoolean("jjkbrp_bf_forced_window")) {
                return 0.0D;
            }
            // addon_bf_chance is a 0-100 percent already scaled by bonuses, caps and the proc-chance gamerule.
            double pct = data.getDouble("addon_bf_chance");
            if (pct > 0.0) {
                double fraction = Math.max(0.0, Math.min(1.0, pct / 100.0));
                if (fraction >= 1.0) {
                    return 0.0D;
                }
                int rolls = Math.max(1, jjkblueredpurple$baseBlackFlashRolls(entity));
                return Math.pow(1.0 - fraction, 1.0 / (double)rolls);
            }
        }
        return DEFAULT_THRESHOLD;
    }

    private static int jjkblueredpurple$baseBlackFlashRolls(Entity entity) {
        if (entity == null) {
            return 1;
        }
        double rolls = 1.0D;
        if (entity instanceof LivingEntity living) {
            MobEffectInstance zone = living.getEffect((MobEffect)JujutsucraftModMobEffects.ZONE.get());
            if (zone != null) {
                rolls += 2.0D + zone.getAmplifier();
            }
            MobEffectInstance deep = living.getEffect((MobEffect)JujutsucraftModMobEffects.DEEP_CONCENTRATION.get());
            if (deep != null) {
                rolls += 75.0D + 5.0D * (double)(deep.getAmplifier() + 1);
            }
            MobEffectInstance special = living.getEffect((MobEffect)JujutsucraftModMobEffects.SPECIAL.get());
            if (special != null && special.getAmplifier() > 0) {
                rolls += 5.0D;
            }
            float hp = living.getHealth();
            float maxHp = living.getMaxHealth();
            rolls += (1.0D - (double)Math.max(hp, 1.0F) / (double)Math.max(maxHp, 1.0F)) * 2.0D;
        }
        if (entity instanceof ServerPlayer player && jjkblueredpurple$hasAdvancement(player, "jujutsucraft:black_flash")) {
            rolls += 1.0D;
        }
        if (entity instanceof Player player) {
            JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null)
                    .orElse(new JujutsucraftModVariables.PlayerVariables());
            if ((int)Math.round(vars.PlayerCurseTechnique) == 21 || (int)Math.round(vars.PlayerCurseTechnique2) == 21) {
                rolls += 3.0D;
            }
        }
        rolls += entity.getPersistentData().getDouble("cnt6") * 2.0D;
        return Math.max(1, (int)Math.round(rolls));
    }

    private static boolean jjkblueredpurple$hasAdvancement(ServerPlayer player, String id) {
        try {
            Advancement advancement = player.server.getAdvancements().getAdvancement(new ResourceLocation(id));
            if (advancement == null) {
                return false;
            }
            AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
            return progress.isDone();
        } catch (Exception ignored) {
            return false;
        }
    }
}
