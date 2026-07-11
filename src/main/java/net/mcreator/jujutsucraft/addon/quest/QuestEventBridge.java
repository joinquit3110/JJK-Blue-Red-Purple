package net.mcreator.jujutsucraft.addon.quest;

import java.util.Map;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Bridges raw Forge gameplay events into {@link QuestSystem#onTrigger(ServerPlayer,
 * QuestSystem.TriggerType, String, int)} calls. All work is server-authoritative and every
 * dispatch branch is gated behind {@link AddonGameRules#QUEST_SYSTEM_ENABLED} (which already ANDs
 * {@code ADDON_ENABLED}) so disabling the gamerule disables every quest trigger without runtime
 * errors.
 *
 * <p>Event coverage:</p>
 * <ul>
 *   <li>{@link LivingDeathEvent} &rarr; kill / clear-building triggers
 *       ({@link QuestSystem.TriggerType#CLEAR_BUILDING}) when the killer is a {@link ServerPlayer}:
 *       once keyed by the victim's entity-type id (kill objectives) and once keyed by the
 *       structure id the victim died inside (clear-building objectives).</li>
 *   <li>{@link TickEvent.PlayerTickEvent} &rarr; {@link QuestSystem.TriggerType#VISIT_BUILDING}:
 *       throttled structure-presence detection that dispatches once per newly entered structure.</li>
 *   <li>{@link #onSkillLeveledUp(ServerPlayer, String)} &rarr;
 *       {@link QuestSystem.TriggerType#SKILL_LEVEL_UP}: notify entry point invoked from
 *       {@code MartialSkills.spendPoint} on a successful upgrade.</li>
 *   <li>{@link #onDomainMasteryLevel(ServerPlayer, int)} &rarr;
 *       {@link QuestSystem.TriggerType#DOMAIN_MASTERY_LEVEL}: notify entry point the domain mastery
 *       system can call when a player's mastery level changes.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class QuestEventBridge {

    private QuestEventBridge() {}

    /** PersistentData key holding the tick of the last throttled visit scan. */
    static final String KEY_VISIT_LAST_TICK = "jjkbrp_quest_visit_last_tick";

    /** PersistentData key holding the structure ids the player is currently standing inside. */
    static final String KEY_VISIT_INSIDE = "jjkbrp_quest_visit_inside";

    /** How often (ticks) the lightweight visit scan runs per player. ~2 seconds. */
    static final int VISIT_SCAN_INTERVAL_TICKS = 40;

    
    //  LivingDeathEvent -> CLEAR_BUILDING (kill / clear-building)
    

    /**
     * Dispatches kill and clear-building triggers when a {@link ServerPlayer} kills an entity.
     * The killer (not the victim) owns the quest progress.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide()) {
            return;
        }
        Entity killer = event.getSource() == null ? null : event.getSource().getEntity();
        if (!(killer instanceof ServerPlayer player)) {
            return;
        }
        // every dispatch gated behind the quest-system gamerule.
        if (!AddonGameRules.enabled(player, AddonGameRules.QUEST_SYSTEM_ENABLED)) {
            return;
        }

        // Kill objective: keyed by the victim's entity-type id.
        ResourceLocation victimType = EntityType.getKey(victim.getType());
        if (victimType != null) {
            QuestSystem.onTrigger(player, QuestSystem.TriggerType.CLEAR_BUILDING, victimType.toString(), 1);
        }

        // Clear-building objective: keyed by the structure the victim died inside, if any.
        if (victim.level() instanceof ServerLevel serverLevel) {
            for (ResourceLocation structureId : structuresAt(serverLevel, victim.blockPosition())) {
                QuestSystem.onTrigger(player, QuestSystem.TriggerType.CLEAR_BUILDING, structureId.toString(), 1);
            }
        }
    }

    
    //  PlayerTickEvent -> VISIT_BUILDING (throttled)
    

    /**
     * Lightweight, throttled structure-presence detection. Every
     * {@link #VISIT_SCAN_INTERVAL_TICKS} ticks the player's current structures are sampled; a
     * {@link QuestSystem.TriggerType#VISIT_BUILDING} trigger is dispatched once for each structure
     * the player has newly entered since the last scan, keyed by its {@code ResourceLocation}.
     */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        // skip all scanning work while the quest system is disabled.
        if (!AddonGameRules.enabled(player, AddonGameRules.QUEST_SYSTEM_ENABLED)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        CompoundTag data = player.getPersistentData();
        long now = player.tickCount;
        long last = data.getLong(KEY_VISIT_LAST_TICK);
        // Throttle: only scan every VISIT_SCAN_INTERVAL_TICKS to avoid per-tick structure cost.
        if (last != 0L && now - last < VISIT_SCAN_INTERVAL_TICKS) {
            return;
        }
        data.putLong(KEY_VISIT_LAST_TICK, now);

        CompoundTag previouslyInside = data.getCompound(KEY_VISIT_INSIDE);
        CompoundTag currentlyInside = new CompoundTag();
        for (ResourceLocation structureId : structuresAt(serverLevel, player.blockPosition())) {
            String key = structureId.toString();
            currentlyInside.putBoolean(key, true);
            // Dispatch only on a fresh entry so a standing player is not counted every scan.
            if (!previouslyInside.getBoolean(key)) {
                QuestSystem.onTrigger(player, QuestSystem.TriggerType.VISIT_BUILDING, key, 1);
            }
        }
        data.put(KEY_VISIT_INSIDE, currentlyInside);
    }

    
    //  Notify entry points (called from other addon systems)
    

    /**
     * Notify hook dispatched on a successful {@code MartialSkills.spendPoint}. Forwards a
     * {@link QuestSystem.TriggerType#SKILL_LEVEL_UP} trigger keyed by the skill id. Guarded
     * so non-player or client callers are ignored without error, and gated behind the quest-system
     * gamerule.
     *
     * @param player  the player whose skill leveled up (server side)
     * @param skillId the upgraded skill's id, used as the trigger target reference
     */
    public static void onSkillLeveledUp(ServerPlayer player, String skillId) {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        if (!AddonGameRules.enabled(player, AddonGameRules.QUEST_SYSTEM_ENABLED)) {
            return;
        }
        QuestSystem.onTrigger(player, QuestSystem.TriggerType.SKILL_LEVEL_UP, skillId, 1);
    }

    /**
     * Notify hook the domain mastery system can call when a player's mastery level changes.
     * Forwards a {@link QuestSystem.TriggerType#DOMAIN_MASTERY_LEVEL} trigger carrying the new
     * level as the amount. Gated behind the quest-system gamerule.
     *
     * @param player the player whose domain mastery level changed (server side)
     * @param level  the new domain mastery level
     */
    public static void onDomainMasteryLevel(ServerPlayer player, int level) {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        if (!AddonGameRules.enabled(player, AddonGameRules.QUEST_SYSTEM_ENABLED)) {
            return;
        }
        QuestSystem.onTrigger(player, QuestSystem.TriggerType.DOMAIN_MASTERY_LEVEL, null, Math.max(0, level));
    }

    
    //  Internal helpers
    

    /**
     * Resolves the {@code ResourceLocation} ids of every structure with a generated piece at
     * {@code pos}. Returns an empty array when none are present. Kept lightweight: a single
     * {@code structureManager} lookup plus a registry key resolution per hit.
     */
    private static ResourceLocation[] structuresAt(ServerLevel level, BlockPos pos) {
        Map<Structure, ? extends Object> structures = level.structureManager().getAllStructuresAt(pos);
        if (structures.isEmpty()) {
            return new ResourceLocation[0];
        }
        Registry<Structure> registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        ResourceLocation[] ids = new ResourceLocation[structures.size()];
        int i = 0;
        for (Structure structure : structures.keySet()) {
            // Confirm the player is actually within a generated piece, not just the bounding box.
            if (!level.structureManager().getStructureWithPieceAt(pos, structure).isValid()) {
                continue;
            }
            ResourceLocation id = registry.getKey(structure);
            if (id != null) {
                ids[i++] = id;
            }
        }
        if (i == ids.length) {
            return ids;
        }
        ResourceLocation[] trimmed = new ResourceLocation[i];
        System.arraycopy(ids, 0, trimmed, 0, i);
        return trimmed;
    }
}
