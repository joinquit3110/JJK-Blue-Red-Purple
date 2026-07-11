package net.mcreator.jujutsucraft.addon.combat;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.minecraft.server.level.ServerPlayer;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forge event wiring for the martial-combat-feel layer.
 *
 * <p>This handler owns the defensive hit/heal flow that is unique to martial combat feel. The
 * authoritative ordering inside {@link #onLivingHurt(LivingHurtEvent)} (run at
 * {@link EventPriority#LOWEST}) is:</p>
 *
 * <ol>
 *   <li><b>I_Frame (Perfect_Dodge)</b> &mdash; an active dodge i-frame window negates the hit before
 *       any other handling, so a coincident dodge always wins over a guard.</li>
 *   <li><b>Damage-taken multiplier</b> &mdash; Cursed Body reduction.</li>
 *   <li><b>Guard / parry / deflect</b> &mdash; {@link GuardSystem#handleGuardedHit}.</li>
 *   <li><b>Combo confirm</b> &mdash; {@link ComboHandler#onRangeAttackConnected}.</li>
 * </ol>
 *
 * <p>Combo {@code resetCombo} wiring (death / logout / dimension change) and the per-tick NPC clash
 * mash ({@code BeatdownClashSystem.tickNpcMash}) are owned by {@code ComboTickHandler} and are
 * intentionally <strong>not</strong> duplicated here to avoid double side effects.</p>
 */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MartialCombatEvents {
    private MartialCombatEvents() {
    }

    /**
     * Hard i-frame enforcement at the earliest cancelable hook. During an active Perfect_Dodge i-frame the
     * incoming attack is canceled here (before vanilla invulnerableTime / damage reduction can let a larger
     * hit partially through), so a glowing/dodging player never takes damage from a covered hit.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide()) return;
        if (GuardSystem.isHeldDeflectDamage(event.getSource())) {
            event.setCanceled(true);
            return;
        }
        NpcCombatBrain.sanitizeNpcDodgeIframe(victim);
        if (DodgeSystem.hasActiveDodgeIframe(victim)) {
            boolean deflected = GuardSystem.tryDeflectIncomingSkill(victim, event.getSource());
            if (!deflected && GuardSystem.shouldReduceUnredirectedSkillDamage(victim, event.getSource())) {
                return;
            }
            event.setCanceled(true);
            GuardSystem.markPerfectDefenseHandled(victim);
            emitPerfectDodgeThrottled(victim);
            grantDefenseXp(victim, event.getSource().getEntity(), XpBalance.Action.PERFECT_DODGE);
            // Perfect_Dodge only adds an offensive response for mastery-level projectile deflect.
            // Melee auto-counter stays tied to a real PARRY guard, not a dodge i-frame.
            if (!deflected) {
                GuardSystem.applyPerfectDodgeParry(victim, event.getSource().getEntity(),
                        event.getSource().getDirectEntity());
            }
            return;
        }

        GuardSystem.GuardOutcome earlyGuard = GuardSystem.handleEarlyPerfectGuard(victim, event.getSource());
        if (earlyGuard == GuardSystem.GuardOutcome.PERFECT_BLOCK || earlyGuard == GuardSystem.GuardOutcome.PARRY) {
            event.setCanceled(true);
            GuardSystem.markPerfectDefenseHandled(victim);
            if (earlyGuard == GuardSystem.GuardOutcome.PERFECT_BLOCK) {
                grantDefenseXp(victim, event.getSource().getEntity(), XpBalance.Action.JUST_GUARD);
            } else {
                grantDefenseXp(victim, event.getSource().getEntity(), XpBalance.Action.PARRY);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide()) return;
        if (GuardSystem.isHeldDeflectDamage(event.getSource())) {
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }

        Entity source = event.getSource().getEntity();
        NpcCombatBrain.sanitizeNpcDodgeIframe(victim);

        // 1. I-frame (Perfect_Dodge emerges): within the invulnerable dodge window, all incoming hit damage
        // is negated, regardless of source (PvP & PvE). Runs early - before any guard handling so a dodge
        // wins over a guard on a coincident hit.
        if (DodgeSystem.hasActiveDodgeIframe(victim)) {
            if (GuardSystem.tryDeflectIncomingSkill(victim, event.getSource())) {
                event.setAmount(0.0f);
                event.setCanceled(true);
                GuardSystem.markPerfectDefenseHandled(victim);
                emitPerfectDodgeThrottled(victim);
                grantDefenseXp(victim, source, XpBalance.Action.PERFECT_DODGE);
                return;
            }
            if (GuardSystem.shouldReduceUnredirectedSkillDamage(victim, event.getSource())) {
                event.setAmount(GuardSystem.reduceUnredirectedSkillDamage(victim, event.getAmount()));
                event.setCanceled(false);
                GuardSystem.markPerfectDefenseHandled(victim);
                emitPerfectDodgeThrottled(victim);
                grantDefenseXp(victim, source, XpBalance.Action.PERFECT_DODGE);
                return;
            }
            event.setAmount(0.0f);
            event.setCanceled(true);
            GuardSystem.markPerfectDefenseHandled(victim);
            emitPerfectDodgeThrottled(victim);
            GuardSystem.applyPerfectDodgeParry(victim, source, event.getSource().getDirectEntity());
            // Defensive XP for a valid Perfect_Dodge: only when the source is a living attacking entity other
            // than the victim. Anti-farm + multiplier + conversion are handled centrally by grantXp.
            grantDefenseXp(victim, source, XpBalance.Action.PERFECT_DODGE);
            return;
        }

        // 2. Damage-taken multiplier (Cursed Body), gated by combat training.
        if (AddonGameRules.enabled(victim, AddonGameRules.COMBAT_TRAINING_ENABLED)) {
            float amount = event.getAmount();
            double takenMultiplier = MartialSkills.damageTakenMultiplier(victim);
            if (takenMultiplier < 0.999) {
                amount = (float)Math.max(0.0, (double)amount * takenMultiplier);
                event.setAmount(amount);
            }
        }
        if (AddonGameRules.enabled(victim.level(), AddonGameRules.NPC_YUTA_ANTI_DEFENSE_TOOL_ENABLED)
                && NpcCombatBrain.hasPermanentYutaAntiDefenseTool(victim)) {
            int takenPercent = AddonGameRules.clampedInt(victim.level(),
                    AddonGameRules.NPC_YUTA_ANTI_DEFENSE_DAMAGE_TAKEN_PERCENT, 35, 1, 100);
            if (takenPercent < 100) {
                event.setAmount((float)Math.max(0.0D, event.getAmount() * (takenPercent / 100.0D)));
            }
        }

        // 3. Time-based Block / Perfect-Block (just-guard) / Parry / Auto-Counter / Projectile-Deflect.
        // Replaces the old RNG perfectBlockChance block; it gates each branch via gamerules and computes
        // guardDeltaTicks from KEY_GUARD_START_TICK itself. No-op if the victim is not guarding / gamerule off.
        GuardSystem.GuardOutcome guardOutcome = GuardSystem.handleGuardedHit(event, victim, source);

        // Defensive XP for a valid Just_Guard (Perfect_Block) / Parry: routed through the unified grantXp action
        // so anti-farm + multiplier + conversion are handled centrally.
        if (guardOutcome == GuardSystem.GuardOutcome.PERFECT_BLOCK) {
            GuardSystem.markPerfectDefenseHandled(victim);
            grantDefenseXp(victim, source, XpBalance.Action.JUST_GUARD);
        } else if (guardOutcome == GuardSystem.GuardOutcome.PARRY) {
            GuardSystem.markPerfectDefenseHandled(victim);
            grantDefenseXp(victim, source, XpBalance.Action.PARRY);
        }

        // 4. Combo confirm for a connected ranged/physical hit that still deals damage.
        if (source instanceof LivingEntity && !event.isCanceled() && event.getAmount() > 0.0f
                && AddonGameRules.enabled(victim.level(), AddonGameRules.COMBO_SYSTEM_ENABLED)) {
            ComboHandler.onRangeAttackConnected(victim.level(), source, victim, event.getAmount());
        }
    }

    /**
     * Reduces/interrupts RCT recovery while the entity is the victim of an active beatdown.
     * Gated by the MARTIAL_RCT_BEATDOWN_INTERRUPT_ENABLED gamerule.
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;
        if (!entity.hasEffect((MobEffect) JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())) return;

        boolean beatdownActive = ComboHandler.isBeatdownVictim(entity);
        boolean interruptEnabled = AddonGameRules.enabled(entity.level(),
                AddonGameRules.MARTIAL_RCT_BEATDOWN_INTERRUPT_ENABLED);
        float allowed = ComboHandler.rctRecoveryUnderBeatdown(event.getAmount(), beatdownActive, interruptEnabled);
        if (allowed < event.getAmount()) {
            if (allowed <= 0.0f) {
                event.setCanceled(true);
            } else {
                event.setAmount(allowed);
            }
        }
    }

    /**
     * Grants defensive XP for a valid defensive action through the unified {@code grantXp} path.
     *
     * <p>The entire defensive-XP path is gated behind {@link AddonGameRules#MARTIAL_DEFENSE_XP_ENABLED}.
     * XP is granted only in a valid situation: {@code source} is an attacking {@link LivingEntity} other
     * than {@code victim} (no self-damage, no environmental/non-entity source) - otherwise {@code grantXp}
     * is <strong>not</strong> called. {@code sourceId = attacker.getStringUUID()} so the unified anti-farm
     * by (victim, attacker, action) tuple is handled centrally.</p>
     */
    private static void grantDefenseXp(LivingEntity victim, Entity source, XpBalance.Action action) {
        if (!AddonGameRules.enabled(victim.level(), AddonGameRules.MARTIAL_DEFENSE_XP_ENABLED)) return;
        // Filter out invalid situations via the pure valid-defense predicate (Req 2.4, Property 5):
        // self-damage or a non-living / environmental source -> no XP granted.
        boolean hasLivingAttacker = source instanceof LivingEntity;
        boolean attackerIsSelf = source == victim;
        if (!XpBalance.isValidDefense(hasLivingAttacker, attackerIsSelf)) return;
        CombatTrainingHandler.grantXp(victim, action, ((LivingEntity) source).getStringUUID());
    }

    /**
     * Emits Perfect_Dodge feedback at most once per ~5 ticks per player, so multiple hits negated within a
     * single i-frame window don't spam the sound / network packet.
     */
    private static void emitPerfectDodgeThrottled(LivingEntity victim) {
        if (!(victim instanceof ServerPlayer player)) return;
        long now = player.tickCount;
        long last = player.getPersistentData().getLong("jjkbrp_perfect_dodge_fx_tick");
        if (now - last < 5L) return;
        player.getPersistentData().putLong("jjkbrp_perfect_dodge_fx_tick", now);
        DodgeSystem.emitPerfectDodgeFeedback(player);
    }
}
