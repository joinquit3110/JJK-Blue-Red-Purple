package net.mcreator.jujutsucraft.addon.yuta;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.ModItems;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.logic.SlashVfxPolicy;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.mcreator.jujutsucraft.addon.limb.SeveredLimbEntity;
import net.mcreator.jujutsucraft.addon.util.DomainAddonUtils;
import net.mcreator.jujutsucraft.addon.util.SlashVfxEmitter;
import net.mcreator.jujutsucraft.entity.Rika2Entity;
import net.mcreator.jujutsucraft.entity.RikaEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.DomainActiveProcedure;
import net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure;
import net.mcreator.jujutsucraft.procedures.LogicStartProcedure;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = "jjkblueredpurple")
public final class YutaCopyStore {
    public static final String KEY_STORE = "jjkaddon_yuta_rika_copy_store";
    public static final String KEY_SELECTED = "selected_yuta_copied_technique";
    public static final String KEY_SELECTED_RECORD = "selected_yuta_copied_record_uuid";
    public static final String KEY_SELECTED_COPY_MODE = "jjkaddon_yuta_copy_selected";
    public static final String KEY_SUREHIT_RECORD = "jjkaddon_yuta_surehit_record_uuid";
    public static final String KEY_SUREHIT_SKILL = "jjkaddon_yuta_surehit_skill";
    public static final String KEY_PURE_LOVE_CLEARED = "jjkaddon_yuta_pure_love_store_cleared";
    public static final String KEY_HAD_CURSE_LIFTED = "jjkaddon_yuta_had_curse_lifted";
    public static final String KEY_COPY_RUNTIME_ACTIVE = "jjkaddon_yuta_copy_runtime_active";
    public static final String KEY_COPY_RUNTIME_SKILL = "jjkaddon_yuta_copy_runtime_skill";
    public static final String KEY_COPY_RUNTIME_TEXTBOX = "jjkaddon_yuta_copy_runtime_textbox";
    public static final String KEY_COPY_RUNTIME_NAME = "jjkaddon_yuta_copy_runtime_name";
    public static final String KEY_COPY_RUNTIME_COOLDOWN_UNTIL = "jjkaddon_yuta_copy_runtime_cooldown_until";
    public static final String KEY_COPY_RUNTIME_COOLDOWN_MAX = "jjkaddon_yuta_copy_runtime_cooldown_max";
    public static final String KEY_DOMAIN_SUREHIT_BRIDGE_ACTIVE = "jjkaddon_yuta_domain_surehit_bridge_active";
    public static final String KEY_DOMAIN_SUREHIT_BRIDGE_TECHNIQUE = "jjkaddon_yuta_domain_surehit_bridge_technique";
    public static final String KEY_DOMAIN_SUREHIT_BRIDGE_SKILL = "jjkaddon_yuta_domain_surehit_bridge_skill";
    public static final String KEY_DOMAIN_SUREHIT_NO_CE_CHARGE = "jjkaddon_yuta_domain_surehit_no_ce_charge";
    public static final int RIKA_TEXTBOX_BG = 0xFF7C3AED;
    public static final int RIKA_TEXTBOX_TEXT = 0xFFFFFFFF;
    public static final int YUTA_RIKA_SELECT_ID = 10;
    public static final String ITEM_MARKER = "jjkaddon_yuta_limb_copy_item";
    public static final String ITEM_SOURCE_UUID = "jjkaddon_source_uuid";
    public static final String ITEM_SOURCE_NAME = "jjkaddon_source_name";
    public static final String ITEM_EVENT_ID = "jjkaddon_sever_event_id";
    public static final String ITEM_PART = "jjkaddon_body_part";
    public static final String ITEM_CT1 = "jjkaddon_source_PlayerCurseTechnique";
    public static final String ITEM_CT2 = "jjkaddon_source_PlayerCurseTechnique2";
    public static final String ITEM_TEMPORARY = "jjkaddon_temporary";
    public static final String ITEM_USES = "jjkaddon_uses_remaining";
    public static final String ITEM_KIND = "jjkaddon_yuta_catalyst_kind";
    public static final String ITEM_SUCCESS_CHANCE = "jjkaddon_yuta_success_chance";
    public static final String ITEM_PLAYER_LIMB_PENDING = "jjkaddon_yuta_player_limb_pending";
    public static final String ITEM_NPC_LIMB_SOURCE = "jjkaddon_yuta_npc_limb_source";
    public static final String DOMAIN_SWORD_MARKER = "jjkbrp_yuta_domain_sword";
    public static final String DOMAIN_SWORD_OWNER = "jjkbrp_yuta_domain_sword_owner";
    private static final String KEY_TEN_SHADOWS_PENDING_RECORD = "jjkaddon_yuta_ts_pending_record";
    private static final String KEY_TEN_SHADOWS_PENDING_NUM = "jjkaddon_yuta_ts_pending_num";
    private static final String KEY_TEN_SHADOWS_PENDING_SEEN = "jjkaddon_yuta_ts_pending_seen";
    private static final int MOB_COPY_USES = 5;
    private static final int MIN_COPY_COOLDOWN_TICKS = 200;
    private static final double HAND_DROP_CHANCE = 0.10D;
    private static final double MOB_COPY_DAMAGE_SHARE = 0.20D;
    private static final String MOB_COPY_DAMAGE_PREFIX = "jjkaddon_yuta_copy_damage_";
    private static final double MIN_COPY_CE_COST = 120.0D;
    private static final double COPY_CE_COST_MULTIPLIER = 1.75D;
    private static final String KEY_COPY_COOLDOWN_UNTIL_PREFIX = "jjkaddon_yuta_copy_cooldown_until_";
    private static final String KEY_CLAIMED_NPC_COPY_SOURCES = "jjkaddon_yuta_claimed_npc_copy_sources";
    private static final long JOIN_GRACE_TICKS = 100L;
    private static final String KEY_JOIN_TICK = "jjkaddon_yuta_join_tick";
    private static final Random RANDOM = new Random();

    private YutaCopyStore() {
    }

    public static void spawnLimbCopyItem(LivingEntity owner, String partName) {
        if (!(owner instanceof ServerPlayer player)) {
            return;
        }
        if (!AddonGameRules.yutaLimbCopy(owner)) {
            return;
        }
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(new JujutsucraftModVariables.PlayerVariables());
        spawnLimbCopyItem(owner, partName, vars.PlayerCurseTechnique, vars.PlayerCurseTechnique2, true, true);
    }

    public static void spawnLimbCopyItem(LivingEntity owner, String partName, double technique1, double technique2, boolean temporary, boolean rememberEvent) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return;
        }
        if (!AddonGameRules.yutaLimbCopy(owner)) {
            return;
        }
        if (!isFakeYutaSource(owner) && (isRealYutaPlayer(owner) || isRikaEntity(owner))) {
            return;
        }
        if (!isTechniqueCopyable(technique1) && !isTechniqueCopyable(technique2)) {
            return;
        }
        if (isHeadPart(partName)) {
            return;
        }
        ItemStack stack = createLimbCopyItem(owner, partName, technique1, technique2, temporary);
        ItemEntity drop = new ItemEntity(level, owner.getX(), owner.getY() + 0.6D, owner.getZ(), stack);
        drop.setDeltaMovement((level.random.nextDouble() - 0.5D) * 0.2D, 0.25D, (level.random.nextDouble() - 0.5D) * 0.2D);
        level.addFreshEntity(drop);
        if (rememberEvent && owner instanceof ServerPlayer player) {
            rememberSeverEvent(player, stack.getOrCreateTag().getString(ITEM_EVENT_ID), partName);
        }
    }

    public static ItemStack createLimbCopyItem(LivingEntity owner, String partName, double technique1, double technique2, boolean temporary) {
        return createLimbCopyItem(owner, partName, technique1, technique2, temporary, UUID.randomUUID().toString(), null);
    }

    private static ItemStack createLimbCopyItem(LivingEntity owner, String partName, double technique1, double technique2, boolean temporary, String eventId, Boolean forceHand) {
        boolean hand = forceHand != null ? forceHand.booleanValue() : shouldCreateHand(owner, partName);
        String sourceUuid = owner.getUUID().toString();
        String sourceName = owner.getName().getString();
        ItemStack stack = createLimbCopyItemFromData(sourceUuid, sourceName, partName, technique1, technique2, temporary, eventId, hand, owner.getPersistentData().getBoolean(YutaFakePlayerEntity.KEY_FAKE));
        return stack;
    }

    private static ItemStack createLimbCopyItemFromPending(ServerPlayer collector, CompoundTag pending, boolean hand) {
        ItemStack stack = createLimbCopyItemFromData(
                pending.getString("copy_" + ITEM_SOURCE_UUID),
                pending.getString("copy_" + ITEM_SOURCE_NAME),
                pending.getString("copy_" + ITEM_PART),
                pending.getDouble("copy_" + ITEM_CT1),
                pending.getDouble("copy_" + ITEM_CT2),
                pending.getBoolean("copy_" + ITEM_TEMPORARY),
                pending.getString("copy_" + ITEM_EVENT_ID),
                hand,
                pending.getBoolean("copy_jjkaddon_fake_source"));
        CompoundTag tag = stack.getOrCreateTag();
        if (pending.getBoolean("copy_" + ITEM_NPC_LIMB_SOURCE)) {
            tag.putBoolean(ITEM_NPC_LIMB_SOURCE, true);
            tag.putBoolean("jjkaddon_mob_kill_source", true);
            tag.putInt(ITEM_USES, AddonGameRules.positiveInt(collector, AddonGameRules.YUTA_MOB_COPY_USES, MOB_COPY_USES));
            appendUsesLore(stack, tag.getInt(ITEM_USES));
        } else if (pending.contains("copy_" + ITEM_USES)) {
            tag.putInt(ITEM_USES, pending.getInt("copy_" + ITEM_USES));
            appendUsesLore(stack, tag.getInt(ITEM_USES));
        }
        return stack;
    }

    private static ItemStack createLimbCopyItemFromData(String sourceUuid, String sourceName, String partName,
                                                       double technique1, double technique2, boolean temporary,
                                                       String eventId, boolean hand, boolean fakeSource) {
        ItemStack stack = new ItemStack(hand ? ModItems.YUTA_HAND.get() : ModItems.YUTA_FINGER.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.putBoolean(ITEM_MARKER, true);
        tag.putString(ITEM_SOURCE_UUID, sourceUuid == null ? "" : sourceUuid);
        tag.putString(ITEM_SOURCE_NAME, sourceName == null || sourceName.isBlank() ? "Unknown" : sourceName);
        tag.putString(ITEM_EVENT_ID, eventId == null || eventId.isBlank() ? UUID.randomUUID().toString() : eventId);
        tag.putString(ITEM_PART, partName == null ? "" : partName);
        tag.putDouble(ITEM_CT1, technique1);
        tag.putDouble(ITEM_CT2, technique2);
        tag.putBoolean(ITEM_TEMPORARY, temporary);
        tag.putString(ITEM_KIND, hand ? "hand" : "finger");
        double successChance = hand ? 1.0D : 0.5D;
        tag.putDouble(ITEM_SUCCESS_CHANCE, Math.max(0.0D, Math.min(1.0D, successChance)));
        if (fakeSource) {
            tag.putBoolean("jjkaddon_fake_source", true);
        }
        tag.putString("jjkaddon_limb_item_uuid", UUID.randomUUID().toString());
        String partDisplay = prettyPart(partName);
        stack.setHoverName(Component.literal(hand ? "Cursed Hand" : "Cursed Finger").withStyle(ChatFormatting.LIGHT_PURPLE));
        ListTag lore = new ListTag();
        lore.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal("Rika copy catalyst: " + techniqueName(technique1) + (isTechniqueCopyable(technique2) ? " / " + techniqueName(technique2) : "")).withStyle(ChatFormatting.GRAY))));
        lore.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal("Bound source: " + tag.getString(ITEM_SOURCE_NAME)).withStyle(ChatFormatting.DARK_PURPLE))));
        lore.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal("Memory anchor: " + partDisplay).withStyle(ChatFormatting.DARK_GRAY))));
        stack.getOrCreateTagElement("display").put("Lore", lore);
        return stack;
    }

    private static void appendUsesLore(ItemStack stack, int uses) {
        ListTag lore = stack.getOrCreateTagElement("display").getList("Lore", 8);
        lore.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal("Uses: " + uses).withStyle(ChatFormatting.GRAY))));
        stack.getOrCreateTagElement("display").put("Lore", lore);
    }

    public static void spawnMobKillCopyItem(ServerPlayer yuta, LivingEntity source) {
        if (yuta == null || source == null || !(source.level() instanceof ServerLevel level) || source instanceof Player || !isYuta(yuta)) return;
        if (!AddonGameRules.yutaMobCopy(yuta)) return;
        if (hasClaimedNpcCopySource(yuta, source.getUUID())) return;
        double ct1 = resolveCopyTechnique(source, true);
        double ct2 = resolveCopyTechnique(source, false);
        if (!isTechniqueCopyable(ct1) && !isTechniqueCopyable(ct2)) {
            return;
        }
        ItemStack stack = createLimbCopyItem(source, "cursed_technique", ct1, ct2, false, UUID.randomUUID().toString(), rollHandDropChance(yuta));
        CompoundTag tag = stack.getOrCreateTag();
        tag.putBoolean("jjkaddon_mob_kill_source", true);
        int uses = AddonGameRules.positiveInt(yuta, AddonGameRules.YUTA_MOB_COPY_USES, MOB_COPY_USES);
        tag.putInt(ITEM_USES, uses);
        stack.setHoverName(Component.literal(source.getName().getString() + "'s Cursed Technique Copy").withStyle(ChatFormatting.LIGHT_PURPLE));
        appendUsesLore(stack, uses);
        ItemEntity drop = new ItemEntity(level, source.getX(), source.getY() + 0.6D, source.getZ(), stack);
        drop.setDeltaMovement((level.random.nextDouble() - 0.5D) * 0.2D, 0.25D, (level.random.nextDouble() - 0.5D) * 0.2D);
        level.addFreshEntity(drop);
    }

    private static double resolveCopyTechnique(LivingEntity source, boolean primary) {
        if (source == null) return 0.0D;
        CompoundTag data = source.getPersistentData();
        String directKey = primary ? "PlayerCurseTechnique" : "PlayerCurseTechnique2";
        double direct = data.getDouble(directKey);
        if (isKnownCopyableTechnique(direct)) return normalizedTechniqueId(direct);
        if (!primary) return 0.0D;

        double fromMobType = techniqueFromMobType(source);
        if (isKnownCopyableTechnique(fromMobType)) {
            return normalizedTechniqueId(fromMobType);
        }

        double skill = data.getDouble("skill");
        double fromSkill = techniqueFromRuntimeSkill(skill);
        if (isKnownCopyableTechnique(fromSkill) && runtimeTechniqueMatchesExactMobType(source, fromSkill)) {
            return normalizedTechniqueId(fromSkill);
        }
        double skillDomain = data.getDouble("skill_domain");
        double fromDomain = techniqueFromRuntimeSkill(skillDomain);
        if (isKnownCopyableTechnique(fromDomain) && runtimeTechniqueMatchesExactMobType(source, fromDomain)) {
            return normalizedTechniqueId(fromDomain);
        }
        return 0.0D;
    }

    private static double techniqueFromMobType(LivingEntity source) {
        if (source == null) return 0.0D;
        String className = source.getClass().getSimpleName();
        String registryPath = entityRegistryPath(source);
        if (className == null || className.isBlank() || registryPath.isBlank()) return 0.0D;
        if (registryPath.startsWith("cursed_spirit_grade_") || className.startsWith("CursedSpiritGrade")) {
            return 25.0D;
        }
        return switch (className + "|" + registryPath) {
            case "SukunaEntity|sukuna", "SukunaFushiguroEntity|sukuna_fushiguro", "RyomenSukunaEntity|ryomen_sukuna" -> 1.0D;
            case "GojoSatoruEntity|gojo_satoru", "GojoSatoruSchoolDaysEntity|gojo_satoru_school_days" -> 2.0D;
            case "InumakiTogeEntity|inumaki_toge" -> 3.0D;
            case "JogoEntity|jogo" -> 4.0D;
            case "OkkotsuYutaEntity|okkotsu_yuta", "OkkotsuYutaCullingGameEntity|okkotsu_yuta_culling_game" -> 5.0D;
            case "FushiguroMegumiEntity|fushiguro_megumi", "FushiguroMegumiShibuyaEntity|fushiguro_megumi_shibuya" -> 6.0D;
            case "ChosoEntity|choso", "EsoEntity|eso", "KechizuEntity|kechizu", "KamoNoritoshiEntity|kamo_noritoshi" -> 7.0D;
            case "NaoyaZeninEntity|naoya_zenin", "NaobitoZeninEntity|naobito_zenin", "ZeninNaoyaEntity|zenin_naoya", "ZeninNaobitoEntity|zenin_naobito", "ZeninNaoyaCursedSpiritEntity|zenin_naoya_cursed_spirit" -> 8.0D;
            case "MahitoEntity|mahito" -> 9.0D;
            case "TodoAoiEntity|todo_aoi" -> 10.0D;
            case "MeiMeiEntity|mei_mei", "CrowEntity|crow" -> 11.0D;
            case "GetoSuguruEntity|geto_suguru", "GetoSuguruCurseUserEntity|geto_suguru_curse_user" -> 12.0D;
            case "UroTakakoEntity|uro_takako" -> 13.0D;
            case "TakabaFumihikoEntity|takaba_fumihiko" -> 14.0D;
            case "YorozuEntity|yorozu" -> 15.0D;
            case "UraumeEntity|uraume" -> 16.0D;
            case "TsukumoYukiEntity|tsukumo_yuki" -> 17.0D;
            case "KashimoHajimeEntity|kashimo_hajime" -> 19.0D;
            case "ItadoriYujiEntity|itadori_yuji", "ItadoriYujiShibuyaEntity|itadori_yuji_shibuya", "ItadoriYujiShinjukuEntity|itadori_yuji_shinjuku" -> 21.0D;
            case "ZeninJinichiEntity|zenin_jinichi" -> 22.0D;
            case "KurourushiEntity|kurourushi" -> 23.0D;
            case "SmallpoxDeityEntity|smallpox_deity" -> 25.0D;
            case "ZeninOgiEntity|zenin_ogi" -> 26.0D;
            case "HigurumaHiromiEntity|higuruma_hiromi" -> 27.0D;
            case "KurusuHanaEntity|kurusu_hana" -> 28.0D;
            case "HakariKinjiEntity|hakari_kinji" -> 29.0D;
            case "MiguelEntity|miguel", "MiguelDancerEntity|miguel_dancer" -> 30.0D;
            case "KusakabeAtsuyaEntity|kusakabe_atsuya", "MiwaKasumiEntity|miwa_kasumi" -> 31.0D;
            case "ZeninChojuroEntity|zenin_chojuro" -> 32.0D;
            case "YagaMasamichiEntity|yaga_masamichi" -> 33.0D;
            case "NobaraKugisakiEntity|nobara_kugisaki" -> 34.0D;
            case "YoshinoJunpeiEntity|yoshino_junpei" -> 35.0D;
            case "NishimiyaMomoEntity|nishimiya_momo" -> 36.0D;
            case "DhruvLakdawallaEntity|dhruv_lakdawalla" -> 37.0D;
            case "KenjakuEntity|kenjaku" -> 41.0D;
            case "PandaNormalEntity|panda_normal", "ZeninNobuakiEntity|zenin_nobuaki" -> 42.0D;
            case "RozetsuEntity|rozetsu" -> 43.0D;
            case "ReggieStarEntity|reggie_star" -> 44.0D;
            case "ZeninRantaEntity|zenin_ranta" -> 46.0D;
            case "DagonEntity|dagon" -> 80.0D;
            case "IshigoriRyuEntity|ishigori_ryu", "RyuEntity|ryu" -> 120.0D;
            case "NanamiKentoEntity|nanami_kento" -> 130.0D;
            case "HanamiEntity|hanami" -> 140.0D;
            default -> 0.0D;
        };
    }

    private static String entityRegistryPath(LivingEntity source) {
        if (source == null || source.getType() == null) return "";
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(source.getType());
        return key == null ? "" : key.getPath();
    }

    private static boolean runtimeTechniqueMatchesExactMobType(LivingEntity source, double techniqueId) {
        double expected = techniqueFromMobType(source);
        return isKnownCopyableTechnique(expected) && Math.abs(normalizedTechniqueId(expected) - normalizedTechniqueId(techniqueId)) < 0.001D;
    }

    private static double techniqueFromRuntimeSkill(double runtimeSkill) {
        if (runtimeSkill <= 0.0D) return 0.0D;
        if (runtimeSkill < 100.0D) return runtimeSkill;
        int base = ((int)Math.floor(runtimeSkill / 100.0D)) * 100;
        return switch (base) {
            case 800 -> 80.0D;
            case 1200 -> 120.0D;
            case 1300 -> 130.0D;
            case 1400 -> 140.0D;
            default -> Math.floor(runtimeSkill / 100.0D);
        };
    }

    private static ServerPlayer resolveYutaContributor(Entity entity) {
        if (entity == null) return null;
        if (entity instanceof ServerPlayer player && isYuta(player)) return player;
        if (entity instanceof Projectile projectile) {
            Entity owner = projectile.getOwner();
            if (owner instanceof ServerPlayer player && isYuta(player)) return player;
        }
        if (isRikaEntity(entity)) {
            String ownerUuid = entity.getPersistentData().getString("OWNER_UUID");
            if (ownerUuid != null && !ownerUuid.isBlank() && entity.getServer() != null) {
                try {
                    ServerPlayer owner = entity.getServer().getPlayerList().getPlayer(UUID.fromString(ownerUuid));
                    if (owner != null && isYuta(owner)) return owner;
                } catch (Exception ignored) {
                }
            }
        }
        return null;
    }

    private static ServerPlayer resolveBestYutaContributor(LivingEntity victim) {
        if (victim == null || victim.getServer() == null) return null;
        CompoundTag data = victim.getPersistentData();
        ServerPlayer best = null;
        float bestDamage = 0.0F;
        for (ServerPlayer player : victim.getServer().getPlayerList().getPlayers()) {
            if (!isYuta(player)) continue;
            float required = victim.getMaxHealth() * (float)(MOB_COPY_DAMAGE_SHARE * AddonGameRules.percent(player, AddonGameRules.YUTA_MOB_COPY_DAMAGE_SHARE_PERCENT, 100));
            float damage = data.getFloat(MOB_COPY_DAMAGE_PREFIX + player.getUUID());
            if (damage >= required && damage > bestDamage) {
                bestDamage = damage;
                best = player;
            }
        }
        return best;
    }

    private static boolean hasClaimedNpcCopySource(ServerPlayer yuta, UUID sourceUuid) {
        if (yuta == null || sourceUuid == null) {
            return false;
        }
        ListTag claimed = yuta.getPersistentData().getList(KEY_CLAIMED_NPC_COPY_SOURCES, 8);
        String id = sourceUuid.toString();
        for (int i = 0; i < claimed.size(); ++i) {
            if (id.equals(claimed.getString(i))) {
                return true;
            }
        }
        return false;
    }

    private static void markClaimedNpcCopySource(ServerPlayer yuta, String sourceUuid) {
        if (yuta == null || sourceUuid == null || sourceUuid.isBlank()) {
            return;
        }
        ListTag claimed = yuta.getPersistentData().getList(KEY_CLAIMED_NPC_COPY_SOURCES, 8);
        for (int i = 0; i < claimed.size(); ++i) {
            if (sourceUuid.equals(claimed.getString(i))) {
                return;
            }
        }
        claimed.add(StringTag.valueOf(sourceUuid));
        yuta.getPersistentData().put(KEY_CLAIMED_NPC_COPY_SOURCES, claimed);
    }

    private static void rememberSeverEvent(ServerPlayer player, String eventId, String partName) {
        CompoundTag data = player.getPersistentData();
        ListTag events = data.getList("jjkaddon_yuta_source_sever_events", 10);
        CompoundTag event = new CompoundTag();
        event.putString("eventId", eventId);
        event.putString("part", partName);
        event.putBoolean("active", true);
        event.putBoolean("dead", false);
        events.add(event);
        data.put("jjkaddon_yuta_source_sever_events", events);
    }

    public static void onLimbRegrown(LivingEntity entity, String partName) {
        if (entity == null || entity.level().isClientSide || entity.getServer() == null) {
            return;
        }
        if (!AddonGameRules.yutaCopy(entity)) {
            return;
        }
        UUID source = entity.getUUID();
        String normalized = partName == null ? "" : partName;
        if (entity instanceof ServerPlayer sourcePlayer) {
            markSourceSeverEvents(sourcePlayer, normalized, false, false);
        }
        MinecraftServer server = entity.getServer();
        for (ServerPlayer owner : server.getPlayerList().getPlayers()) {
            boolean changed = false;
            ListTag store = getStore(owner);
            for (int i = 0; i < store.size(); ++i) {
                CompoundTag rec = store.getCompound(i);
                if (!rec.getBoolean("valid") || !rec.getBoolean("temporary")) continue;
                if (!source.toString().equals(rec.getString("sourceUuid"))) continue;
                if (!normalized.equals(rec.getString("bodyPart"))) continue;
                rec.putBoolean("valid", false);
                rec.putString("invalidation", "source_regrown");
                changed = true;
                if (rec.getString("recordUuid").equals(owner.getPersistentData().getString(KEY_SELECTED_RECORD))) {
                    clearSelection(owner);
                }
            }
            boolean removedFinger = removeMatchingFingerFromInventory(owner, source, normalized);
            if (changed) {
                owner.getPersistentData().put(KEY_STORE, store);
                owner.displayClientMessage(Component.literal("§d[Rika] Temporary copied technique revoked: source regenerated " + prettyPart(normalized) + "."), false);
            } else if (removedFinger) {
                owner.displayClientMessage(Component.literal("§d[Rika] A stale finger faded as the source regenerated " + prettyPart(normalized) + "."), false);
            }
        }
        removeMatchingDroppedFingers(server, source, normalized);
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (event.isCanceled()) return;
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide || victim instanceof Player) return;
        ServerPlayer yuta = resolveYutaContributor(event.getSource().getEntity());
        if (yuta == null) {
            yuta = resolveYutaContributor(event.getSource().getDirectEntity());
        }
        if (yuta == null || !AddonGameRules.yutaMobCopy(yuta)) return;
        CompoundTag data = victim.getPersistentData();
        String key = MOB_COPY_DAMAGE_PREFIX + yuta.getUUID();
        float total = data.getFloat(key) + event.getAmount();
        data.putFloat(key, total);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        LivingEntity victim = event.getEntity();
        if (!(victim instanceof ServerPlayer)) {
            ServerPlayer yuta = resolveYutaContributor(event.getSource().getEntity());
            if (yuta == null) {
                yuta = resolveYutaContributor(event.getSource().getDirectEntity());
            }
            if (yuta == null) {
                yuta = resolveBestYutaContributor(victim);
            }
            if (yuta != null && AddonGameRules.yutaMobCopy(yuta)) {
                spawnMobKillCopyItem(yuta, victim);
            }
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer source)) {
            return;
        }
        markSourceSeverEvents(source, null, true, true);
        for (ServerPlayer owner : source.server.getPlayerList().getPlayers()) {
            ListTag store = getStore(owner);
            boolean changed = false;
            for (int i = 0; i < store.size(); ++i) {
                CompoundTag rec = store.getCompound(i);
                if (rec.getBoolean("valid") && rec.getBoolean("temporary") && source.getUUID().toString().equals(rec.getString("sourceUuid"))) {
                    rec.putBoolean("temporary", false);
                    rec.putBoolean("permanent", true);
                    rec.putString("invalidation", "");
                    changed = true;
                }
            }
            if (changed) {
                owner.getPersistentData().put(KEY_STORE, store);
                owner.displayClientMessage(Component.literal("§d[Rika] Temporary copied techniques from " + source.getName().getString() + " became permanent."), false);
            }
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        Entity target = event.getTarget();
        if (!isLimbCopyItem(stack) && RikaCursedToolStorage.tryHandleInteract(event, serverPlayer, target, event.getHand(), stack)) {
            return;
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        Entity target = event.getTarget();
        if (!isLimbCopyItem(stack) && RikaCursedToolStorage.tryHandleInteract(event, serverPlayer, target, event.getHand(), stack)) {
            return;
        }
        if (!isLimbCopyItem(stack)) {
            return;
        }
        if (!AddonGameRules.yutaLimbCopy(serverPlayer)) {
            return;
        }
        if (!isYuta(serverPlayer) || !isValidCopyStoreRika(serverPlayer, target)) {
            serverPlayer.displayClientMessage(Component.literal("§c[Rika] Only Yuta with his valid Rika can consume this."), true);
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }
        if (consumeLimbItem(serverPlayer, target, stack)) {
            clearFedItem(serverPlayer, event.getHand(), stack);
            serverPlayer.swing(event.getHand(), true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        } else {
            event.setCancellationResult(InteractionResult.FAIL);
        }
        event.setCanceled(true);
    }

    private static void clearFedItem(ServerPlayer player, InteractionHand hand, ItemStack usedStack) {
        if (player == null || hand == null) {
            return;
        }
        if (usedStack != null && !usedStack.isEmpty()) {
            usedStack.setCount(0);
        }
        player.setItemInHand(hand, ItemStack.EMPTY);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    private static boolean consumeLimbItem(ServerPlayer owner, Entity rika, ItemStack stack) {
        if (!isLimbCopyItem(stack)) {
            owner.displayClientMessage(Component.literal("§c[Rika] Invalid limb item."), true);
            return false;
        }
        if (!AddonGameRules.yutaCopy(owner)) {
            owner.displayClientMessage(Component.literal("Rika copy is disabled."), true);
            return false;
        }
        CompoundTag tag = stack.getOrCreateTag();
        UUID sourceUuid;
        try {
            sourceUuid = UUID.fromString(tag.getString(ITEM_SOURCE_UUID));
        } catch (Exception ex) {
            owner.displayClientMessage(Component.literal("§c[Rika] Invalid limb memory."), true);
            return false;
        }
        if (sourceUuid.equals(owner.getUUID())) {
            owner.displayClientMessage(Component.literal("Â§c[Rika] Yuta cannot copy from his own severed limb."), true);
            return false;
        }
        double ct1 = tag.getDouble(ITEM_CT1);
        double ct2 = tag.getDouble(ITEM_CT2);
        String eventId = tag.getString(ITEM_EVENT_ID);
        String part = tag.getString(ITEM_PART);
        String sourceName = tag.getString(ITEM_SOURCE_NAME);
        SeverEventState severState = getSourceSeverEventState(owner.server.getPlayerList().getPlayer(sourceUuid), eventId, part);
        if (severState == SeverEventState.UNKNOWN && tag.getBoolean("jjkaddon_fake_source")) {
            severState = isSourceEntityCurrentlyAlive(owner.server, sourceUuid) ? SeverEventState.ACTIVE : SeverEventState.DEAD;
        } else if (severState == SeverEventState.UNKNOWN && tag.getBoolean("jjkaddon_mob_kill_source")) {
            severState = tag.getBoolean(ITEM_TEMPORARY) ? SeverEventState.ACTIVE : SeverEventState.DEAD;
        }
        if (severState == SeverEventState.REGROWN) {
            owner.displayClientMessage(Component.literal("§d[Rika] This finger has gone stale."), true);
            stack.setCount(0);
            return true;
        }
        boolean permanent = severState == SeverEventState.DEAD || !tag.getBoolean(ITEM_TEMPORARY);
        ArrayList<Candidate> pool = new ArrayList<>();
        addCandidates(owner, pool, ct1, "PlayerCurseTechnique");
        addCandidates(owner, pool, ct2, "PlayerCurseTechnique2");
        if (pool.isEmpty()) {
            owner.displayClientMessage(Component.literal("§d[Rika] Rika already knows every move this catalyst can offer."), false);
            playCopyFeedback(owner, false, ct1);
            return true;
        }
        boolean guaranteedGrant = isFiveUseCatalyst(tag);
        double chance = guaranteedGrant ? 1.0D : (tag.contains(ITEM_SUCCESS_CHANCE) ? tag.getDouble(ITEM_SUCCESS_CHANCE) : 1.0D);
        chance *= AddonGameRules.percent(owner, AddonGameRules.YUTA_COPY_SUCCESS_CHANCE_PERCENT, 100);
        String kind = tag.getString(ITEM_KIND).isBlank() ? "finger" : tag.getString(ITEM_KIND);
        if (!guaranteedGrant && RANDOM.nextDouble() > chance) {
            owner.displayClientMessage(Component.literal("§7[Rika] The " + kind + " held no usable technique this time."), false);
            playCopyFeedback(owner, false, ct1);
            return true;
        }
        Collections.shuffle(pool, RANDOM);
        Candidate chosen = pool.get(0);
        ListTag store = getStore(owner);
        String recordUuid = UUID.randomUUID().toString();
        CompoundTag rec = new CompoundTag();
        rec.putString("recordUuid", recordUuid);
        rec.putString("sourceUuid", sourceUuid.toString());
        rec.putString("sourceName", sourceName == null || sourceName.isBlank() ? "Unknown" : sourceName);
        rec.putString("sourceItemUuid", stack.getOrCreateTag().getString("jjkaddon_limb_item_uuid").isBlank() ? UUID.randomUUID().toString() : stack.getOrCreateTag().getString("jjkaddon_limb_item_uuid"));
        rec.putDouble("techniqueId", chosen.techniqueId);
        rec.putInt("moveSelectId", chosen.moveSelectId);
        rec.putDouble("runtimeSkill", runtimeSkill(chosen.techniqueId, chosen.moveSelectId));
        rec.putString("moveName", chosen.moveName);
        rec.putString("sourceSlot", chosen.slot);
        rec.putBoolean("temporary", !permanent);
        rec.putBoolean("permanent", permanent);
        rec.putString("severEventId", eventId);
        rec.putString("bodyPart", part);
        rec.putBoolean("valid", true);
        rec.putString("invalidation", "");
        rec.putLong("learnedTimestamp", owner.level().getGameTime());
        rec.putDouble("skill", chosen.runtimeSkill());
        rec.putDouble("effect", chosen.techniqueId);
        rec.putDouble("COOLDOWN_TICKS", defaultCooldown(chosen.techniqueId, chosen.moveSelectId));
        rec.putDouble("cost", defaultCost(chosen.techniqueId, chosen.moveSelectId));
        rec.putString("displayName", displayName(chosen.techniqueId, chosen.moveName, sourceName));
        if (tag.contains(ITEM_USES)) {
            rec.putInt("usesRemaining", tag.getInt(ITEM_USES));
        }
        store.add(rec);
        owner.getPersistentData().put(KEY_STORE, store);
        owner.getPersistentData().putString(KEY_SELECTED_RECORD, recordUuid);
        owner.getPersistentData().putDouble(KEY_SELECTED, rec.getDouble("skill"));
        owner.getPersistentData().putBoolean(KEY_SELECTED_COPY_MODE, true);
        playCopyFeedback(owner, true, chosen.techniqueId);
        owner.displayClientMessage(Component.literal("§d[Rika] Learned " + techniqueName(chosen.techniqueId) + ": " + chosen.moveName + " from " + sourceName + "."), false);
        owner.displayClientMessage(Component.literal("§d[Rika] Digested 1 copied move from this catalyst."), false);
        int learnedTechniqueId = (int)Math.round(chosen.techniqueId);
        {
            boolean complete = true;
            for (MoveInfo move : copyableMoves(learnedTechniqueId)) {
                if (!hasDuplicate(owner, learnedTechniqueId, move.selectId())) {
                    complete = false;
                    break;
                }
            }
            if (complete) {
                owner.displayClientMessage(Component.literal("§d[Rika] " + techniqueName(learnedTechniqueId) + " is now fully digested."), false);
                playFullBuffFeedback(owner, learnedTechniqueId);
            }
        }
        return true;
    }

    private static boolean isFiveUseCatalyst(CompoundTag tag) {
        return tag != null && tag.contains(ITEM_USES);
    }

    private static boolean shouldCreateHand(LivingEntity owner, String partName) {
        String part = partName == null ? "" : partName.toLowerCase();
        boolean eligible = part.contains("arm") || part.contains("hand");
        return eligible && rollHandDropChance(owner);
    }

    private static boolean rollHandDropChance(Entity context) {
        double chance = HAND_DROP_CHANCE * AddonGameRules.percent(context, AddonGameRules.YUTA_HAND_DROP_CHANCE_PERCENT, 100);
        return RANDOM.nextDouble() < chance;
    }

    private static boolean isArmPart(String partName) {
        if (partName == null) {
            return false;
        }
        String part = partName.toLowerCase(java.util.Locale.ROOT);
        return "left_arm".equals(part) || "right_arm".equals(part);
    }

    public static void attachPlayerLimbCopyData(LivingEntity owner, String partName, Entity limbEntity) {
        if (!(owner instanceof ServerPlayer player) || limbEntity == null || !isArmPart(partName) || isRealYutaPlayer(owner)) {
            return;
        }
        if (!AddonGameRules.yutaLimbCopy(player)) {
            return;
        }
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(new JujutsucraftModVariables.PlayerVariables());
        if (!isTechniqueCopyable(vars.PlayerCurseTechnique) && !isTechniqueCopyable(vars.PlayerCurseTechnique2)) {
            return;
        }
        String eventId = UUID.randomUUID().toString();
        writePendingLimbCopyData(limbEntity, owner, partName, vars.PlayerCurseTechnique, vars.PlayerCurseTechnique2, true, eventId, false, 0);
        rememberSeverEvent(player, eventId, partName);
    }

    public static void attachNpcLimbCopyData(LivingEntity owner, String partName, Entity limbEntity) {
        if (owner == null || owner instanceof Player || limbEntity == null || !isArmPart(partName)) {
            return;
        }
        if (!AddonGameRules.yutaLimbCopy(owner)) {
            return;
        }
        double ct1 = resolveCopyTechnique(owner, true);
        double ct2 = resolveCopyTechnique(owner, false);
        if (!isTechniqueCopyable(ct1) && !isTechniqueCopyable(ct2)) {
            return;
        }
        int uses = AddonGameRules.positiveInt(owner, AddonGameRules.YUTA_MOB_COPY_USES, MOB_COPY_USES);
        writePendingLimbCopyData(limbEntity, owner, partName, ct1, ct2, false, UUID.randomUUID().toString(), true, uses);
    }

    private static void writePendingLimbCopyData(Entity limbEntity, LivingEntity source, String partName,
                                                double technique1, double technique2, boolean temporary,
                                                String eventId, boolean npcSource, int uses) {
        CompoundTag data = limbEntity.getPersistentData();
        data.putBoolean(ITEM_PLAYER_LIMB_PENDING, true);
        data.putString("copy_" + ITEM_SOURCE_UUID, source.getUUID().toString());
        data.putString("copy_" + ITEM_SOURCE_NAME, source.getName().getString());
        data.putString("copy_" + ITEM_EVENT_ID, eventId == null || eventId.isBlank() ? UUID.randomUUID().toString() : eventId);
        data.putString("copy_" + ITEM_PART, partName == null ? "" : partName);
        data.putDouble("copy_" + ITEM_CT1, technique1);
        data.putDouble("copy_" + ITEM_CT2, technique2);
        data.putBoolean("copy_" + ITEM_TEMPORARY, temporary);
        data.putBoolean("copy_" + ITEM_NPC_LIMB_SOURCE, npcSource);
        if (uses > 0) {
            data.putInt("copy_" + ITEM_USES, uses);
        }
        if (source.getPersistentData().getBoolean(YutaFakePlayerEntity.KEY_FAKE)) {
            data.putBoolean("copy_jjkaddon_fake_source", true);
        }
    }

    private static void playCopyFeedback(ServerPlayer owner, boolean success, double techniqueId) {
        if (!(owner.level() instanceof ServerLevel level)) return;
        int id = (int)Math.round(techniqueId);
        level.sendParticles(success ? ParticleTypes.ENCHANT : ParticleTypes.SMOKE, owner.getX(), owner.getY() + 1.0D, owner.getZ(), success ? 36 : 16, 0.55D, 0.45D, 0.55D, success ? 0.08D : 0.02D);
        level.playSound(null, owner.blockPosition(), success ? (id == 3 ? SoundEvents.NOTE_BLOCK_BELL.get() : SoundEvents.ENCHANTMENT_TABLE_USE) : SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, success ? 0.85F : 0.55F, success ? (0.85F + (id % 7) * 0.08F) : 0.7F);
    }

    private static void playFullBuffFeedback(ServerPlayer owner, double techniqueId) {
        if (!(owner.level() instanceof ServerLevel level)) return;
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, owner.getX(), owner.getY() + 1.0D, owner.getZ(), 48, 0.7D, 0.7D, 0.7D, 0.12D);
        level.playSound(null, owner.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 1.25F);
    }

    private static void addCandidates(ServerPlayer owner, List<Candidate> pool, double techniqueId, String slot) {
        if (!isTechniqueCopyable(techniqueId)) {
            return;
        }
        for (MoveInfo move : copyableMoves(techniqueId)) {
            if (!hasDuplicate(owner, techniqueId, move.selectId())) {
                pool.add(new Candidate(techniqueId, move.selectId(), move.name(), slot));
            }
        }
    }

    private static void markSourceSeverEvents(ServerPlayer source, String partName, boolean active, boolean dead) {
        ListTag events = source.getPersistentData().getList("jjkaddon_yuta_source_sever_events", 10);
        boolean changed = false;
        String normalized = partName == null ? null : partName;
        for (int i = 0; i < events.size(); ++i) {
            CompoundTag event = events.getCompound(i);
            if (normalized != null && !normalized.equals(event.getString("part"))) continue;
            event.putBoolean("active", active);
            event.putBoolean("dead", dead);
            changed = true;
        }
        if (changed) {
            source.getPersistentData().put("jjkaddon_yuta_source_sever_events", events);
        }
    }

    private static SeverEventState getSourceSeverEventState(ServerPlayer source, String eventId, String partName) {
        if (source == null || eventId == null || eventId.isBlank()) return SeverEventState.UNKNOWN;
        ListTag events = source.getPersistentData().getList("jjkaddon_yuta_source_sever_events", 10);
        for (int i = 0; i < events.size(); ++i) {
            CompoundTag event = events.getCompound(i);
            if (!eventId.equals(event.getString("eventId"))) continue;
            if (partName != null && !partName.isBlank() && !partName.equals(event.getString("part"))) return SeverEventState.UNKNOWN;
            if (event.getBoolean("dead")) return SeverEventState.DEAD;
            return event.getBoolean("active") ? SeverEventState.ACTIVE : SeverEventState.REGROWN;
        }
        return SeverEventState.UNKNOWN;
    }

    private static boolean isTechniqueCopyable(double techniqueId) {
        return isKnownCopyableTechnique(techniqueId);
    }

    private static boolean isKnownCopyableTechnique(double techniqueId) {
        int id = (int)Math.round(techniqueId);
        return Math.abs(techniqueId - id) < 0.001D && switch (id) {
            case 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19,
                 21, 22, 23, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37,
                 41, 42, 43, 44, 46, 80, 120, 130, 140 -> true;
            default -> false;
        };
    }

    private static double normalizedTechniqueId(double techniqueId) {
        return (double)Math.round(techniqueId);
    }

    private static boolean hasDuplicate(ServerPlayer owner, double techniqueId, int moveSelectId) {
        ListTag store = getStore(owner);
        for (int i = 0; i < store.size(); ++i) {
            CompoundTag rec = store.getCompound(i);
            if (!rec.getBoolean("valid")) continue;
            int recMove = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
            if (Math.abs(rec.getDouble("techniqueId") - techniqueId) < 0.001D && recMove == moveSelectId) return true;
        }
        return false;
    }

    public static boolean isYuta(ServerPlayer player) {
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(new JujutsucraftModVariables.PlayerVariables());
        return vars.PlayerCurseTechnique == 5.0D || vars.PlayerCurseTechnique2 == 5.0D;
    }

    public static boolean isActiveYuta(ServerPlayer player) {
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(new JujutsucraftModVariables.PlayerVariables());
        double activeTechnique = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        return Math.abs(activeTechnique - 5.0D) < 0.001D;
    }

    public static boolean hasValidRikaOrDomain(ServerPlayer player) {
        if (resolveValidRika(player).isPresent()) return true;
        return hasValidYutaDomain(player);
    }

    private static boolean hasValidYutaDomain(ServerPlayer player) {
        return player != null && player.hasEffect((MobEffect)JujutsucraftModMobEffects.DOMAIN_EXPANSION.get()) && !player.getPersistentData().getBoolean("Failed") && Math.abs(player.getPersistentData().getDouble("skill_domain") - 5.0D) < 0.001D;
    }

    private static boolean inPostLoginGrace(ServerPlayer player) {
        long joinTick = player.getPersistentData().getLong(KEY_JOIN_TICK);
        return joinTick > 0L && player.level().getGameTime() - joinTick < JOIN_GRACE_TICKS;
    }

    public static void markDomainSword(ItemStack stack, ServerPlayer owner) {
        if (stack == null || stack.isEmpty() || !stack.is(JujutsucraftModItems.SWORD_OKKOTSU_YUTA.get())) {
            return;
        }
        CompoundTag tag = stack.getOrCreateTag();
        tag.putBoolean(DOMAIN_SWORD_MARKER, true);
        if (owner != null) {
            tag.putString(DOMAIN_SWORD_OWNER, owner.getUUID().toString());
        }
    }

    private static boolean isAddonDomainSword(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(JujutsucraftModItems.SWORD_OKKOTSU_YUTA.get()) && stack.hasTag() && stack.getOrCreateTag().getBoolean(DOMAIN_SWORD_MARKER);
    }

    public static Optional<Entity> resolveValidRika(ServerPlayer owner) {
        if (owner == null || !(owner.level() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        String uuid = owner.getPersistentData().getString("RIKA_UUID");
        if (uuid != null && !uuid.isBlank()) {
            try {
                UUID expectedUuid = UUID.fromString(uuid);
                Entity target = level.getEntity(expectedUuid);
                if (target != null && target.getUUID().equals(expectedUuid) && isValidCopyStoreRika(owner, target)) {
                    return Optional.of(target);
                }
            } catch (Exception ignored) {
            }
            return Optional.empty();
        }
        return findNearbyValidRika(owner, level);
    }

    public static boolean isValidCopyStoreRika(Player owner, Entity target) {
        if (owner == null || target == null || !isCopyStoreRikaType(target)) return false;
        CompoundTag ownerData = owner.getPersistentData();
        CompoundTag targetData = target.getPersistentData();
        String ownerUuid = targetData.getString("OWNER_UUID");
        if (ownerUuid != null && !ownerUuid.isBlank()) {
            return ownerUuid.equals(owner.getUUID().toString());
        }
        String rikaUuid = ownerData.getString("RIKA_UUID");
        if (rikaUuid != null && !rikaUuid.isBlank()) {
            if (!rikaUuid.equals(target.getUUID().toString())) return false;
            restoreRikaOwnerData(owner, target);
            return true;
        }
        return owner instanceof ServerPlayer serverOwner && isNearbyActiveRikaFallback(serverOwner, target);
    }

    private static boolean isCopyStoreRikaType(Entity target) {
        return target instanceof RikaEntity || target instanceof Rika2Entity;
    }

    public static boolean isRikaEntity(Entity target) {
        return isCopyStoreRikaType(target);
    }

    public static boolean isFakeYutaSource(Entity entity) {
        return entity != null && entity.getPersistentData().getBoolean(YutaFakePlayerEntity.KEY_FAKE);
    }

    public static boolean isRealYutaPlayer(Entity entity) {
        return entity instanceof ServerPlayer player && !isFakeYutaSource(entity) && isYuta(player);
    }

    private static void restoreRikaOwnerData(Player owner, Entity target) {
        CompoundTag ownerData = owner.getPersistentData();
        CompoundTag targetData = target.getPersistentData();
        targetData.putString("OWNER_UUID", owner.getUUID().toString());
        double friend = ownerData.getDouble("friend_num");
        if (friend != 0.0D) {
            targetData.putDouble("friend_num", friend);
            targetData.putDouble("friend_num_worker", friend);
        } else {
            double targetFriend = targetData.getDouble("friend_num");
            if (targetFriend != 0.0D) {
                ownerData.putDouble("friend_num", targetFriend);
                ownerData.putDouble("friend_num_worker", targetFriend);
            }
        }
    }

    private static Optional<Entity> findNearbyValidRika(ServerPlayer owner, ServerLevel level) {
        AABB box = owner.getBoundingBox().inflate(32.0D);
        for (Entity candidate : level.getEntities(owner, box, YutaCopyStore::isCopyStoreRikaType)) {
            if (isValidCopyStoreRika(owner, candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    private static boolean isNearbyActiveRikaFallback(ServerPlayer owner, Entity target) {
        String rikaUuid = owner.getPersistentData().getString("RIKA_UUID");
        if (rikaUuid != null && !rikaUuid.isBlank()) return false;
        if (owner.distanceToSqr(target) > 8.0D * 8.0D) return false;
        CompoundTag data = target.getPersistentData();
        String ownerUuid = data.getString("OWNER_UUID");
        if (ownerUuid != null && !ownerUuid.isBlank() && !ownerUuid.equals(owner.getUUID().toString())) return false;
        double friend = owner.getPersistentData().getDouble("friend_num");
        if (friend == 0.0D || Math.abs(friend - data.getDouble("friend_num")) > 0.001D) return false;
        return target.isAlive() && (data.getDouble("despawn_flag") == 0.0D || data.getDouble("despawn_flag") == 2.0D);
    }

    public static boolean isLimbCopyItem(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag() && stack.getOrCreateTag().getBoolean(ITEM_MARKER);
    }

    private static boolean isMatchingFinger(ItemStack stack, UUID sourceUuid, String part) {
        if (!isLimbCopyItem(stack) || sourceUuid == null) {
            return false;
        }
        CompoundTag tag = stack.getOrCreateTag();
        if (!tag.contains(ITEM_SOURCE_UUID) || !tag.contains(ITEM_PART)) {
            return false;
        }
        return sourceUuid.toString().equals(tag.getString(ITEM_SOURCE_UUID)) && (part == null ? "" : part).equals(tag.getString(ITEM_PART));
    }

    private static boolean removeMatchingFingerFromInventory(ServerPlayer player, UUID sourceUuid, String part) {
        boolean removed = false;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); ++slot) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!isMatchingFinger(stack, sourceUuid, part)) {
                continue;
            }
            stack.setCount(0);
            player.getInventory().setItem(slot, ItemStack.EMPTY);
            removed = true;
        }
        if (removed) {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }
        return removed;
    }

    private static void removeMatchingDroppedFingers(MinecraftServer server, UUID sourceUuid, String part) {
        if (server == null) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof ItemEntity itemEntity && isMatchingFinger(itemEntity.getItem(), sourceUuid, part)) {
                    itemEntity.getItem().setCount(0);
                    itemEntity.discard();
                }
            }
        }
    }

    private static boolean isSourceEntityCurrentlyAlive(MinecraftServer server, UUID sourceUuid) {
        if (server == null || sourceUuid == null) {
            return false;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(sourceUuid);
        if (player != null) {
            return player.isAlive() && !player.isDeadOrDying();
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(sourceUuid);
            if (entity instanceof LivingEntity living) {
                return living.isAlive() && !living.isDeadOrDying();
            }
        }
        return false;
    }

    public static ListTag getStore(ServerPlayer player) {
        return player.getPersistentData().getList(KEY_STORE, 10).copy();
    }

    private static boolean isBannedCopiedTenShadowsMove(double techniqueId, int moveSelectId) {
        if (Math.round(techniqueId) != 6L) return false;
        return switch (moveSelectId) {
            case 7, 17, 18 -> true;
            default -> false;
        };
    }

    private static boolean isAllowedCopiedYutaSelfMove(double techniqueId, int moveSelectId) {
        if (Math.round(techniqueId) != 5L) return true;
        return switch (moveSelectId) {
            case 5, 6, 7 -> true;
            default -> false;
        };
    }

    private static void sanitizeBannedCopiedTenShadowsRecords(ServerPlayer player) {
        if (player == null) return;
        ListTag store = getStore(player);
        boolean changed = false;
        for (int i = 0; i < store.size(); ++i) {
            CompoundTag rec = store.getCompound(i);
            int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
            if (rec.getBoolean("valid") && isBannedCopiedTenShadowsMove(rec.getDouble("techniqueId"), moveSelectId)) {
                rec.putBoolean("valid", false);
                rec.putString("invalidation", "banned_ten_shadows_copy");
                changed = true;
                player.getPersistentData().remove(cooldownKey(rec));
                clearCopiedTenShadowsPending(player, rec.getString("recordUuid"));
            }
        }
        if (changed) {
            player.getPersistentData().put(KEY_STORE, store);
            clearSelection(player);
            clearSureHit(player);
        }
    }

    private static void sanitizeUnsafeCopiedYutaSelfRecords(ServerPlayer player) {
        if (player == null) return;
        ListTag store = getStore(player);
        boolean changed = false;
        for (int i = 0; i < store.size(); ++i) {
            CompoundTag rec = store.getCompound(i);
            int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
            if (rec.getBoolean("valid") && !isAllowedCopiedYutaSelfMove(rec.getDouble("techniqueId"), moveSelectId)) {
                rec.putBoolean("valid", false);
                rec.putString("invalidation", "unsafe_yuta_self_copy");
                changed = true;
                player.getPersistentData().remove(cooldownKey(rec));
            }
        }
        if (changed) {
            player.getPersistentData().put(KEY_STORE, store);
            clearSelection(player);
            clearSureHit(player);
        }
    }

    public static List<CompoundTag> validRecords(ServerPlayer player) {
        sanitizeBannedCopiedTenShadowsRecords(player);
        sanitizeUnsafeCopiedYutaSelfRecords(player);
        repairCopiedRecordRuntimeSkills(player);
        ArrayList<CompoundTag> out = new ArrayList<>();
        ListTag store = getStore(player);
        for (int i = 0; i < store.size(); ++i) {
            CompoundTag rec = store.getCompound(i);
            int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
            if (rec.getBoolean("valid") && rec.getDouble("skill") > 0.0D && !isBannedCopiedTenShadowsMove(rec.getDouble("techniqueId"), moveSelectId) && isAllowedCopiedYutaSelfMove(rec.getDouble("techniqueId"), moveSelectId)) out.add(rec.copy());
        }
        return out;
    }

    private static void repairCopiedRecordRuntimeSkills(ServerPlayer player) {
        if (player == null) return;
        ListTag store = getStore(player);
        boolean changed = false;
        for (int i = 0; i < store.size(); ++i) {
            CompoundTag rec = store.getCompound(i);
            if (!rec.getBoolean("valid")) continue;
            double techniqueId = rec.getDouble("techniqueId");
            int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
            double expectedSkill = runtimeSkill(techniqueId, moveSelectId);
            if (Math.abs(rec.getDouble("skill") - expectedSkill) > 0.001D || Math.abs(rec.getDouble("runtimeSkill") - expectedSkill) > 0.001D) {
                rec.putDouble("skill", expectedSkill);
                rec.putDouble("runtimeSkill", expectedSkill);
                rec.putDouble("effect", techniqueId);
                rec.putString("moveName", moveName(techniqueId, moveSelectId));
                rec.putString("displayName", displayName(techniqueId, rec.getString("moveName"), rec.getString("sourceName")));
                changed = true;
            }
        }
        if (changed) {
            player.getPersistentData().put(KEY_STORE, store);
            String selectedUuid = player.getPersistentData().getString(KEY_SELECTED_RECORD);
            for (int i = 0; i < store.size(); ++i) {
                CompoundTag rec = store.getCompound(i);
                if (selectedUuid.equals(rec.getString("recordUuid"))) {
                    player.getPersistentData().putDouble(KEY_SELECTED, rec.getDouble("skill"));
                    break;
                }
            }
        }
    }

    public static Optional<CompoundTag> selectedRecord(ServerPlayer player) {
        String selectedUuid = player.getPersistentData().getString(KEY_SELECTED_RECORD);
        if (selectedUuid == null || selectedUuid.isBlank() || !player.getPersistentData().getBoolean(KEY_SELECTED_COPY_MODE)) {
            return Optional.empty();
        }
        List<CompoundTag> valid = validRecords(player);
        for (CompoundTag rec : valid) {
            if (rec.getString("recordUuid").equals(selectedUuid)) return Optional.of(rec);
        }
        clearSelection(player);
        return Optional.empty();
    }

    public static boolean hasSelectedCopy(ServerPlayer player) {
        return player != null
                && player.getPersistentData().getBoolean(KEY_SELECTED_COPY_MODE)
                && !player.getPersistentData().getString(KEY_SELECTED_RECORD).isBlank();
    }

    public static boolean isRikaCopyAnchorSelect(double selectId) {
        return (int)Math.round(selectId) == YUTA_RIKA_SELECT_ID;
    }

    public static boolean isRikaCopyAnchorSelected(ServerPlayer player) {
        if (player == null || !isActiveYuta(player)) {
            return false;
        }
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(new JujutsucraftModVariables.PlayerVariables());
        String name = vars.PlayerSelectCurseTechniqueName;
        return isRikaCopyAnchorSelect(vars.PlayerSelectCurseTechnique)
            && name != null
            && !name.isBlank()
            && !"-----".equals(name);
    }

    private static boolean selectRikaCopyAnchor(ServerPlayer player) {
        if (player == null || !isActiveYuta(player)) {
            return false;
        }
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).ifPresent(cap -> {
            boolean previousNoChange = cap.noChangeTechnique;
            cap.noChangeTechnique = true;
            cap.PlayerSelectCurseTechnique = YUTA_RIKA_SELECT_ID;
            cap.syncPlayerVariables((Entity)player);
            KeyChangeTechniqueOnKeyPressedProcedure.execute((LevelAccessor)player.level(), player.getX(), player.getY(), player.getZ(), (Entity)player);
            cap.noChangeTechnique = previousNoChange;
            cap.syncPlayerVariables((Entity)player);
        });
        return isRikaCopyAnchorSelected(player);
    }

    public static boolean validateSelectedCopyAnchor(ServerPlayer player, boolean notify) {
        if (!hasSelectedCopy(player)) {
            return true;
        }
        if (!AddonGameRules.yutaCopy(player) || !isActiveYuta(player) || !hasValidRikaOrDomain(player)) {
            clearSelection(player);
            if (notify && player != null) {
                player.displayClientMessage(Component.literal("\u00a7e[Rika] Copied technique selection cancelled: Rika is unavailable."), true);
            }
            return false;
        }
        if (!isRikaCopyAnchorSelected(player)) {
            clearSelection(player);
            if (notify) {
                player.displayClientMessage(Component.literal("\u00a7e[Rika] Copied technique selection cancelled."), true);
            }
            return false;
        }
        return true;
    }

    private static boolean canUseSelectedCopyFromRika(ServerPlayer player) {
        if (!validateSelectedCopyAnchor(player, true)) {
            return false;
        }
        int rikaCooldown = ModNetworking.getPerSkillCooldownTicksForEntry(player, 5, YUTA_RIKA_SELECT_ID);
        if (rikaCooldown > 0) {
            player.displayClientMessage(Component.literal("\u00a7e[Rika] Rika is still on cooldown: " + ((rikaCooldown + 19) / 20) + "s."), true);
            return false;
        }
        if (!LogicStartProcedure.execute((Entity)player)) {
            player.displayClientMessage(Component.translatable("jujutsu.message.dont_use"), true);
            return false;
        }
        return true;
    }

    public static boolean selectRecord(ServerPlayer player, String recordUuid) {
        if (player == null || !AddonGameRules.yutaCopy(player) || !isActiveYuta(player) || !hasValidRikaOrDomain(player)) {
            if (player != null) {
                player.displayClientMessage(Component.literal("\u00a7c[Rika] Rika or Authentic Mutual Love is required."), true);
            }
            return false;
        }
        for (CompoundTag rec : validRecords(player)) {
            if (!rec.getString("recordUuid").equals(recordUuid)) continue;
            player.getPersistentData().putString(KEY_SELECTED_RECORD, recordUuid);
            player.getPersistentData().putDouble(KEY_SELECTED, rec.getDouble("skill"));
            player.getPersistentData().putBoolean(KEY_SELECTED_COPY_MODE, true);
            player.getPersistentData().putBoolean("addon_bf_skill_use_charge_session", false);
            if (!selectRikaCopyAnchor(player)) {
                clearSelection(player);
                player.displayClientMessage(Component.literal("\u00a7e[Rika] Rika skill is unavailable."), true);
                return false;
            }
            player.displayClientMessage(Component.literal("\u00a7d[Rika] Selected " + rec.getString("displayName") + "."), true);
            return true;
        }
        return false;
    }

    public static void clearSelection(ServerPlayer player) {
        player.getPersistentData().remove(KEY_SELECTED_RECORD);
        player.getPersistentData().putDouble(KEY_SELECTED, 0.0D);
        player.getPersistentData().remove(KEY_SELECTED_COPY_MODE);
    }

    public static void clearTransientYutaRuntimeState(ServerPlayer player) {
        if (player == null || isActiveYuta(player)) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        double selectedSkill = data.getDouble(KEY_SELECTED);
        double skill = data.getDouble("skill");
        clearSelection(player);
        clearSureHit(player);
        clearCopiedRuntimeState(player);
        clearCopiedRuntimeCooldownWindow(player);
        if (isVanillaHardcodedCopyRuntime(skill) || (selectedSkill > 0.0D && Math.abs(skill - selectedSkill) <= 0.001D)) {
            data.putDouble("skill", 0.0D);
            data.putDouble("effect", 0.0D);
            data.putBoolean("PRESS_Z", false);
        }
        data.remove("jjkaddon_yuta_surehit_runtime_skill");
    }

    public static String activeCopiedRuntimeTextBox(Entity entity, int skillTag) {
        if (entity == null || skillTag <= 0) {
            return "";
        }
        CompoundTag data = entity.getPersistentData();
        if (!data.getBoolean(KEY_COPY_RUNTIME_ACTIVE)) {
            return "";
        }
        if ((int)Math.round(data.getDouble(KEY_COPY_RUNTIME_SKILL)) != skillTag) {
            return "";
        }
        return data.getString(KEY_COPY_RUNTIME_TEXTBOX);
    }

    public static void clearCopiedRuntimeState(ServerPlayer player) {
        if (player == null) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        data.remove(KEY_COPY_RUNTIME_ACTIVE);
        data.remove(KEY_COPY_RUNTIME_SKILL);
        data.remove(KEY_COPY_RUNTIME_TEXTBOX);
        data.remove(KEY_COPY_RUNTIME_NAME);
    }

    public static void clearCopiedRuntimeCooldownWindow(ServerPlayer player) {
        if (player == null) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        data.remove(KEY_COPY_RUNTIME_COOLDOWN_UNTIL);
        data.remove(KEY_COPY_RUNTIME_COOLDOWN_MAX);
    }

    public static boolean hasCopiedRuntimeCooldownWindow(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        CompoundTag data = player.getPersistentData();
        long until = data.getLong(KEY_COPY_RUNTIME_COOLDOWN_UNTIL);
        if (until <= 0L) {
            return false;
        }
        if (until <= player.level().getGameTime()) {
            clearCopiedRuntimeCooldownWindow(player);
            return false;
        }
        return true;
    }

    public static int copiedRuntimeCooldownRemainingTicks(ServerPlayer player) {
        if (!hasCopiedRuntimeCooldownWindow(player)) {
            return 0;
        }
        long until = player.getPersistentData().getLong(KEY_COPY_RUNTIME_COOLDOWN_UNTIL);
        return (int)Math.max(0L, Math.min(Integer.MAX_VALUE, until - player.level().getGameTime()));
    }

    public static int copiedRuntimeCooldownMaxTicks(ServerPlayer player) {
        if (!hasCopiedRuntimeCooldownWindow(player)) {
            return 0;
        }
        return Math.max(0, player.getPersistentData().getInt(KEY_COPY_RUNTIME_COOLDOWN_MAX));
    }

    private static void markCopiedRuntimeCooldownWindow(ServerPlayer player, int cooldownTicks, long now) {
        if (player == null || cooldownTicks <= 0) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        data.putLong(KEY_COPY_RUNTIME_COOLDOWN_UNTIL, now + (long)cooldownTicks);
        data.putInt(KEY_COPY_RUNTIME_COOLDOWN_MAX, cooldownTicks);
    }

    private static void tickCopiedRuntimeState(ServerPlayer player) {
        if (player == null) {
            return;
        }
        hasCopiedRuntimeCooldownWindow(player);
        CompoundTag data = player.getPersistentData();
        if (!data.getBoolean(KEY_COPY_RUNTIME_ACTIVE)) {
            return;
        }
        double copiedSkill = data.getDouble(KEY_COPY_RUNTIME_SKILL);
        double currentSkill = data.getDouble("skill");
        if (currentSkill == 0.0D || Math.abs(currentSkill - copiedSkill) > 0.001D) {
            clearCopiedRuntimeState(player);
        }
    }

    public static Optional<CompoundTag> sureHitRecord(ServerPlayer player) {
        String recordUuid = player.getPersistentData().getString(KEY_SUREHIT_RECORD);
        if (recordUuid == null || recordUuid.isBlank()) return Optional.empty();
        for (CompoundTag rec : validRecords(player)) {
            if (recordUuid.equals(rec.getString("recordUuid")) && isValidSureHitRecord(rec)) return Optional.of(rec);
        }
        clearSureHit(player);
        return Optional.empty();
    }

    public static void clearSureHit(ServerPlayer player) {
        player.getPersistentData().remove(KEY_SUREHIT_RECORD);
        player.getPersistentData().remove(KEY_SUREHIT_SKILL);
        player.getPersistentData().remove("jjkaddon_yuta_surehit_runtime_skill");
    }

    public static boolean setSureHit(ServerPlayer player, String recordUuid) {
        if (player == null || recordUuid == null || recordUuid.isBlank()) {
            return false;
        }
        for (CompoundTag rec : validRecords(player)) {
            if (!recordUuid.equals(rec.getString("recordUuid")) || !isValidSureHitRecord(rec)) {
                continue;
            }
            CompoundTag data = player.getPersistentData();
            String previousSureHit = data.getString(KEY_SUREHIT_RECORD);
            boolean changingSureHitInDomain = hasValidYutaDomain(player) && !recordUuid.equals(previousSureHit);
            if (changingSureHitInDomain && !consumeSureHitChangeCost(player, rec)) {
                return false;
            }
            data.putString(KEY_SUREHIT_RECORD, recordUuid);
            data.putDouble(KEY_SUREHIT_SKILL, rec.getDouble("skill"));
            data.putDouble("jjkaddon_yuta_surehit_runtime_skill", rec.getDouble("skill"));
            player.displayClientMessage(Component.literal("\u00a7d[Rika] Surehit : " + techniqueName(rec.getDouble("techniqueId")) + "."), true);
            return true;
        }
        player.displayClientMessage(Component.literal("\u00a7e[Rika] Selected sure-hit is no longer valid."), true);
        return false;
    }

    private static boolean consumeSureHitChangeCost(ServerPlayer player, CompoundTag rec) {
        if (!AddonGameRules.yutaSureHitChangeCost(player)) {
            return true;
        }
        double cost = effectiveCopyCost(player, rec) * AddonGameRules.percent(player, AddonGameRules.YUTA_SUREHIT_CHANGE_COST_PERCENT, 100);
        if (player == null || player.isCreative() || cost <= 0.0D) {
            return true;
        }
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null)
                .orElse(new JujutsucraftModVariables.PlayerVariables());
        if (vars.PlayerCursePower < cost) {
            player.displayClientMessage(Component.literal("\u00a7c[Rika] Not enough cursed energy to change sure-hit. Need " + (int)Math.ceil(cost) + "."), true);
            return false;
        }
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).ifPresent(cap -> {
            cap.PlayerCursePower = Math.max(0.0D, cap.PlayerCursePower - cost);
            cap.syncPlayerVariables((Entity)player);
        });
        return true;
    }

    public static boolean isValidSureHitRecord(CompoundTag rec) {
        if (rec == null || !rec.getBoolean("valid")) return false;
        double skill = rec.getDouble("skill");
        double techniqueId = rec.getDouble("techniqueId");
        int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
        return skill >= 100.0D && !(skill >= 500.0D && skill < 600.0D) && skill % 100.0D <= 20.0D && !isDomainMove(techniqueId, moveSelectId, rec.getString("moveName"));
    }

    public static int resetCopies(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        ListTag store = getStore(player);
        int count = store.size();
        CompoundTag data = player.getPersistentData();
        for (int i = 0; i < store.size(); ++i) {
            data.remove(cooldownKey(store.getCompound(i)));
        }
        data.put(KEY_STORE, new ListTag());
        clearSelection(player);
        clearSureHit(player);
        clearCopiedRuntimeState(player);
        clearCopiedRuntimeCooldownWindow(player);
        return count;
    }

    public static boolean removeRecord(ServerPlayer player, String recordUuid) {
        if (player == null || recordUuid == null || recordUuid.isBlank()) {
            return false;
        }
        ListTag store = getStore(player);
        ListTag kept = new ListTag();
        CompoundTag removed = null;
        CompoundTag data = player.getPersistentData();
        for (int i = 0; i < store.size(); ++i) {
            CompoundTag rec = store.getCompound(i);
            if (recordUuid.equals(rec.getString("recordUuid"))) {
                removed = rec.copy();
                data.remove(cooldownKey(rec));
                clearCopiedTenShadowsPending(player, recordUuid);
                continue;
            }
            kept.add(rec);
        }
        if (removed == null) {
            player.displayClientMessage(Component.literal("\u00a7e[Rika] Copied technique is no longer valid."), true);
            return false;
        }
        data.put(KEY_STORE, kept);
        if (recordUuid.equals(data.getString(KEY_SELECTED_RECORD))) {
            clearSelection(player);
        }
        if (recordUuid.equals(data.getString(KEY_SUREHIT_RECORD))) {
            clearSureHit(player);
        }
        player.displayClientMessage(Component.literal("\u00a7d[Rika] Removed " + removed.getString("displayName") + "."), true);
        return true;
    }

    public static boolean activateSelected(ServerPlayer player) {
        if (!AddonGameRules.yutaCopy(player) || !isActiveYuta(player) || !hasValidRikaOrDomain(player)) {
            player.displayClientMessage(Component.literal("\u00a7c[Rika] Rika or Authentic Mutual Love is required."), true);
            return false;
        }
        if (!hasSelectedCopy(player)) {
            player.displayClientMessage(Component.literal("\u00a7e[Rika] No copied technique selected."), true);
            return false;
        }
        if (!canUseSelectedCopyFromRika(player)) {
            return false;
        }
        return activateRecord(player, selectedRecord(player), false);
    }

    public static boolean activateDomainSwordCopy(ServerPlayer player) {
        if (!AddonGameRules.yutaDomainSword(player) || !isActiveYuta(player) || !hasValidRikaOrDomain(player)) {
            player.displayClientMessage(Component.literal("§c[Rika] Authentic Mutual Love or Rika is required."), true);
            return false;
        }
        List<CompoundTag> candidates = new ArrayList<>();
        for (CompoundTag rec : validRecords(player)) {
            if (isUsableDomainSwordRecord(rec)) {
                candidates.add(rec);
            }
        }
        if (candidates.isEmpty()) {
            player.displayClientMessage(Component.literal("§e[Rika] No copied technique available for this sword."), true);
            return false;
        }
        CompoundTag chosen = candidates.get(RANDOM.nextInt(candidates.size()));
        return activateRecord(player, Optional.of(chosen), true);
    }

    private static boolean isUsableDomainSwordRecord(CompoundTag rec) {
        int moveSelectId = rec != null && rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
        return rec != null && rec.getBoolean("valid") && rec.getDouble("skill") > 0.0D && !isBannedCopiedTenShadowsMove(rec.getDouble("techniqueId"), moveSelectId) && !isDomainMove(rec.getDouble("techniqueId"), moveSelectId, rec.getString("moveName"));
    }

    private static void markCopiedRuntimeActivation(ServerPlayer player, CompoundTag rec, String exactDisplayName) {
        if (player == null || rec == null) {
            return;
        }
        String safeName = exactDisplayName == null || exactDisplayName.isBlank() ? rec.getString("displayName") : exactDisplayName;
        String textBox = "Rika\n" + safeName;
        CompoundTag data = player.getPersistentData();
        data.putBoolean(KEY_COPY_RUNTIME_ACTIVE, true);
        data.putDouble(KEY_COPY_RUNTIME_SKILL, rec.getDouble("skill"));
        data.putString(KEY_COPY_RUNTIME_NAME, safeName);
        data.putString(KEY_COPY_RUNTIME_TEXTBOX, textBox);
        selectRikaCopyAnchor(player);
        ModNetworking.showTechniqueNameTextBox(player, textBox, RIKA_TEXTBOX_BG, RIKA_TEXTBOX_TEXT, true);
        ModNetworking.protectTechniqueTextBox(player, ModNetworking.TECHNIQUE_NAME_TEXTBOX_TICKS);
    }

    private static String exactCopiedSkillDisplayName(CompoundTag rec) {
        if (rec == null) {
            return "";
        }
        double techniqueId = rec.getDouble("techniqueId");
        int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
        String moveName = rec.getString("moveName");
        if (Math.round(techniqueId) == 6L && rec.contains("moveSelectId")) {
            moveName = tenShadowsWheelMoveName(moveSelectId);
        }
        if (moveName == null || moveName.isBlank()) {
            moveName = YutaCopyStore.moveName(techniqueId, moveSelectId);
        }
        return techniqueName(techniqueId) + ": " + moveName;
    }

    private static boolean activateRecord(ServerPlayer player, Optional<CompoundTag> opt, boolean fromDomainSword) {
        if (!AddonGameRules.yutaCopy(player) || (fromDomainSword && !AddonGameRules.yutaDomainSword(player))) {
            return false;
        }
        if (player.getPersistentData().getDouble("skill") != 0.0D) {
            player.displayClientMessage(Component.literal("§c[Rika] Finish your current technique first."), true);
            return false;
        }
        if (opt.isEmpty()) {
            player.displayClientMessage(Component.literal(fromDomainSword ? "§e[Rika] No copied technique available for this sword." : "§e[Rika] No copied technique selected."), true);
            return false;
        }
        CompoundTag rec = opt.get();
        int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
        if (!isAllowedCopiedYutaSelfMove(rec.getDouble("techniqueId"), moveSelectId)) {
            invalidateRecord(player, rec.getString("recordUuid"), "unsafe_yuta_self_copy");
            player.displayClientMessage(Component.literal("§e[Rika] This copied Yuta/Rika move was removed."), true);
            return false;
        }
        if (rec.contains("usesRemaining") && rec.getInt("usesRemaining") <= 0) {
            invalidateRecord(player, rec.getString("recordUuid"), "uses_exhausted");
            player.displayClientMessage(Component.literal("§e[Rika] This copied technique has no uses remaining."), true);
            return false;
        }
        int cooldownTicks = effectiveCopyCooldownTicks(player, rec);
        double cost = effectiveCopyCost(player, rec);
        long now = player.level().getGameTime();
        String cooldownKey = cooldownKey(rec);
        boolean copiedTenShadows = isCopiedTenShadowsRecord(rec);
        int copiedTenShadowsMoveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
        int copiedTenShadowsNum = tenShadowsTechniqueNumForMove(copiedTenShadowsMoveSelectId);
        String copiedTenShadowsMoveName = copiedTenShadowsDisplayName(rec);
        if (copiedTenShadows && copiedTenShadowsNum > 0 && isCopiedTenShadowsActive(player, copiedTenShadowsNum)) {
            int recalled = recallCopiedTenShadows(player, copiedTenShadowsNum);
            if (recalled > 0) {
                markCopiedTenShadowsPending(player, rec, copiedTenShadowsNum, true);
                player.displayClientMessage(Component.literal("§d[Rika] Recalled Ten Shadows: " + copiedTenShadowsMoveName + "."), true);
                return true;
            }
            clearStaleCopiedTenShadowsState(player, copiedTenShadowsNum);
            player.displayClientMessage(Component.literal("§e[Rika] No active Ten Shadows shikigami found to recall."), true);
            return false;
        }
        long cooldownUntil = player.getPersistentData().getLong(cooldownKey);
        if (cooldownUntil > now) {
            long remaining = cooldownUntil - now;
            String message = copiedTenShadows
                ? "§e[Rika] Ten Shadows: " + copiedTenShadowsMoveName + " is still on cooldown: " + ((remaining + 19L) / 20L) + "s."
                : "§e[Rika] This copied skill is still on cooldown: " + ((remaining + 19L) / 20L) + "s.";
            player.displayClientMessage(Component.literal(message), true);
            return false;
        }
        if (copiedTenShadows && copiedTenShadowsNum > 0) {
            if (isCopiedTenShadowsActive(player, copiedTenShadowsNum) || hasActiveTenShadowsEntity(player, copiedTenShadowsNum)) {
                return false;
            }
            cullLowestWeightShikigamiIfNeeded(player, copiedTenShadowsNum, shikigamiWeightForNum(copiedTenShadowsNum));
        }
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(new JujutsucraftModVariables.PlayerVariables());
        if (!player.isCreative() && vars.PlayerCursePower < cost) {
            String message = copiedTenShadows
                ? "§c[Rika] Not enough cursed energy for Ten Shadows: " + copiedTenShadowsMoveName + ". Need " + (int)Math.ceil(cost) + "."
                : "§c[Rika] Not enough cursed energy. Need " + (int)Math.ceil(cost) + ".";
            player.displayClientMessage(Component.literal(message), true);
            return false;
        }
        if (!player.isCreative()) {
            player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).ifPresent(cap -> {
                cap.PlayerCursePower = Math.max(0.0D, cap.PlayerCursePower - cost);
                cap.syncPlayerVariables((Entity)player);
            });
        }
        if (!copiedTenShadows) {
            player.getPersistentData().putLong(cooldownKey, now + (long)cooldownTicks);
        }
        if (!fromDomainSword) {
            markCopiedRuntimeCooldownWindow(player, cooldownTicks, now);
        }
        prepareCopiedTenShadowsState(player, rec);
        String exactDisplayName = exactCopiedSkillDisplayName(rec);
        markCopiedRuntimeActivation(player, rec, exactDisplayName);
        player.getPersistentData().putDouble("skill", rec.getDouble("skill"));
        player.getPersistentData().putDouble("effect", rec.getDouble("effect"));
        player.getPersistentData().putDouble("COOLDOWN_TICKS", cooldownTicks);
        player.getPersistentData().putBoolean("PRESS_Z", true);
        player.addEffect(new MobEffectInstance((MobEffect)JujutsucraftModMobEffects.CURSED_TECHNIQUE.get(), Integer.MAX_VALUE, 0, false, false));
        boolean freeDomainSwordCast = fromDomainSword && hasValidYutaDomain(player);
        if (rec.contains("usesRemaining") && !freeDomainSwordCast) {
            decrementRecordUse(player, rec.getString("recordUuid"));
        }
        if (copiedTenShadows && copiedTenShadowsNum > 0) {
            markCopiedTenShadowsPending(player, rec, copiedTenShadowsNum, false);
            player.displayClientMessage(Component.literal("§d[Rika] Activated Ten Shadows: " + copiedTenShadowsMoveName + (fromDomainSword ? " from Authentic Mutual Love." : ".")), true);
        } else {
            player.displayClientMessage(Component.literal("§d[Rika] Activated " + rec.getString("displayName") + (fromDomainSword ? " from Authentic Mutual Love." : ".")), true);
        }
        return true;
    }

    private static boolean isCopiedTenShadowsRecord(CompoundTag rec) {
        return rec != null && Math.round(rec.getDouble("techniqueId")) == 6L;
    }

    private static String copiedTenShadowsDisplayName(CompoundTag rec) {
        int moveSelectId = rec != null && rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
        return tenShadowsWheelMoveName(moveSelectId);
    }

    public static boolean isCopiedTenShadowsMoveActive(ServerPlayer player, CompoundTag rec) {
        if (!isCopiedTenShadowsRecord(rec)) return false;
        int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
        int tenShadowsNum = tenShadowsTechniqueNumForMove(moveSelectId);
        return tenShadowsNum > 0 && isCopiedTenShadowsActive(player, tenShadowsNum);
    }

    private static void markCopiedTenShadowsPending(ServerPlayer player, CompoundTag rec, int tenShadowsNum, boolean alreadySeenActive) {
        CompoundTag data = player.getPersistentData();
        data.putString(KEY_TEN_SHADOWS_PENDING_RECORD, rec.getString("recordUuid"));
        data.putInt(KEY_TEN_SHADOWS_PENDING_NUM, tenShadowsNum);
        data.putBoolean(KEY_TEN_SHADOWS_PENDING_SEEN, alreadySeenActive);
    }

    private static void clearCopiedTenShadowsPending(ServerPlayer player, String recordUuid) {
        CompoundTag data = player.getPersistentData();
        if (recordUuid == null || recordUuid.isBlank() || recordUuid.equals(data.getString(KEY_TEN_SHADOWS_PENDING_RECORD))) {
            data.remove(KEY_TEN_SHADOWS_PENDING_RECORD);
            data.remove(KEY_TEN_SHADOWS_PENDING_NUM);
            data.remove(KEY_TEN_SHADOWS_PENDING_SEEN);
        }
    }

    private static int countCopiedTenShadowsActive(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel)) return 0;
        ServerLevel level = (ServerLevel)player.level();
        double friend = player.getPersistentData().getDouble("friend_num");
        if (friend == 0.0D) return 0;
        int count = 0;
        for (Entity candidate : level.getEntities(player, player.getBoundingBox().inflate(128.0D), e -> isActiveTenShadowsEntityFor(player, e, friend))) {
            count += tenShadowsWeight(candidate);
            if (count >= 2) return count;
        }
        return count;
    }

    private static boolean isCopiedTenShadowsActive(ServerPlayer player, int tenShadowsNum) {
        if (player == null || tenShadowsNum <= 0) return false;
        return player.getPersistentData().getDouble("TenShadowsTechnique" + tenShadowsNum) == -1.0D || hasActiveTenShadowsEntity(player, tenShadowsNum);
    }

    private static boolean hasActiveTenShadowsEntity(ServerPlayer player, int tenShadowsNum) {
        if (player == null || tenShadowsNum <= 0 || !(player.level() instanceof ServerLevel)) return false;
        ServerLevel level = (ServerLevel)player.level();
        double friend = player.getPersistentData().getDouble("friend_num");
        if (friend == 0.0D) return false;
        for (Entity candidate : level.getEntities(player, player.getBoundingBox().inflate(128.0D), e -> isActiveTenShadowsEntityFor(player, e, friend))) {
            if (returnTenShadowsNum(candidate) == tenShadowsNum) return true;
        }
        return false;
    }

    private static boolean isActiveTenShadowsEntityFor(ServerPlayer player, Entity candidate, double friend) {
        if (candidate == null || !candidate.isAlive() || candidate == player) return false;
        CompoundTag data = candidate.getPersistentData();
        return candidate.getType().is(TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("jujutsucraft:ten_shadows_technique")))
            && !data.getBoolean("domain_entity")
            && data.getBoolean("Ambush")
            && Math.abs(data.getDouble("friend_num") - friend) < 0.001D;
    }

    private static int recallCopiedTenShadows(ServerPlayer player, int tenShadowsNum) {
        if (player == null || tenShadowsNum <= 0 || !(player.level() instanceof ServerLevel level)) return 0;
        double friend = player.getPersistentData().getDouble("friend_num");
        if (friend == 0.0D) return 0;
        int recalled = 0;
        for (Entity candidate : level.getEntities(player, player.getBoundingBox().inflate(128.0D), e -> isActiveTenShadowsEntityFor(player, e, friend))) {
            int candidateNum = returnTenShadowsNum(candidate);
            if (candidateNum != tenShadowsNum) continue;
            ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(candidate.getType());
            String registryPath = key == null ? "" : key.getPath();
            boolean isRabbit = "rabbit_escape".equals(registryPath);
            int particleCount = isRabbit ? 10 : 80;
            double spread = isRabbit ? 0.25D : 0.5D;
            level.sendParticles(ParticleTypes.PORTAL,
                candidate.getX(),
                candidate.getY() + candidate.getBbHeight() * 0.5D,
                candidate.getZ(),
                particleCount, spread, spread, spread, 0.0D);
            candidate.getPersistentData().putBoolean("flag_despawn", true);
            recalled++;
        }
        if (recalled > 0) {
            clearStaleCopiedTenShadowsState(player, tenShadowsNum);
            player.getPersistentData().putDouble("skill", 0.0D);
            player.getPersistentData().putBoolean("PRESS_Z", false);
        }
        return recalled;
    }

    private static void clearStaleCopiedTenShadowsState(ServerPlayer player, int tenShadowsNum) {
        if (player == null || tenShadowsNum <= 0) return;
        CompoundTag data = player.getPersistentData();
        String key = "TenShadowsTechnique" + tenShadowsNum;
        if (data.getDouble(key) == -1.0D) {
            data.putDouble(key, 1.0D);
        }
        if (tenShadowsNum == 3) {
            if (data.getDouble("TenShadowsTechnique1") > -2.0D) data.putDouble("TenShadowsTechnique1", 1.0D);
            if (data.getDouble("TenShadowsTechnique2") > -2.0D) data.putDouble("TenShadowsTechnique2", 1.0D);
        }
        if (tenShadowsNum == 13 && data.getDouble("TenShadowsTechnique4") > -2.0D) {
            data.putDouble("TenShadowsTechnique4", 1.0D);
        }
        data.putDouble("NUM_TenShadowsTechnique", Math.max(0.0D, data.getDouble("NUM_TenShadowsTechnique") - 1.0D));
    }

    private static int tenShadowsWeight(Entity entity) {
        return entity != null && entity.getType().toString().contains("rabbit_escape") ? 0 : 1;
    }

    private static int returnTenShadowsNum(Entity entity) {
        if (entity == null) return -1;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        String path = key == null ? "" : key.getPath();
        if ("divine_dog_white".equals(path)) return 1;
        if ("divine_dog_black".equals(path)) return 2;
        if ("divine_dog_totality".equals(path)) return 3;
        if ("nue".equals(path)) return 4;
        if ("great_serpent".equals(path)) return 5;
        if ("toad".equals(path) || "toad2".equals(path) || "mahoraga_frog".equals(path)) return 6;
        if ("max_elephant".equals(path)) return 7;
        if ("rabbit_escape".equals(path)) return 8;
        if ("round_deer".equals(path)) return 9;
        if ("piercing_ox".equals(path)) return 10;
        if ("tiger_funeral".equals(path)) return 11;
        if ("eight_handled_sword_divergent_sila_divine_general_mahoraga".equals(path)) return 14;
        return -1;
    }

    private static double shikigamiWeightForEntity(Entity e) {
        if (e == null) return 1.0D;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        String path = key == null ? "" : key.getPath();
        if ("max_elephant".equals(path)) return 2.0D;
        if ("rabbit_escape".equals(path)) return 0.025D;
        return 1.0D;
    }

    private static double shikigamiWeightForNum(int tenShadowsNum) {
        if (tenShadowsNum == 7) return 2.0D;
        if (tenShadowsNum == 8) return 0.025D;
        return 1.0D;
    }

    private static double totalCopiedShikigamiWeight(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) return 0.0D;
        double friend = player.getPersistentData().getDouble("friend_num");
        if (friend == 0.0D) return 0.0D;
        double total = 0.0D;
        for (Entity candidate : level.getEntities(player, player.getBoundingBox().inflate(128.0D), e -> isActiveTenShadowsEntityFor(player, e, friend))) {
            total += shikigamiWeightForEntity(candidate);
        }
        return total;
    }

    private static void cullLowestWeightShikigamiIfNeeded(ServerPlayer player, int newTenShadowsNum, double newWeight) {
        if (player == null || !(player.level() instanceof ServerLevel level)) return;
        double friend = player.getPersistentData().getDouble("friend_num");
        if (friend == 0.0D) return;
        while (totalCopiedShikigamiWeight(player) + newWeight > 2.0D) {
            List<Entity> candidates = new ArrayList<>();
            for (Entity candidate : level.getEntities(player, player.getBoundingBox().inflate(128.0D), e -> isActiveTenShadowsEntityFor(player, e, friend))) {
                if (returnTenShadowsNum(candidate) == newTenShadowsNum) continue;
                if (candidate.getPersistentData().getBoolean("flag_despawn")) continue;
                candidates.add(candidate);
            }
            if (candidates.isEmpty()) break;
            candidates.sort((a, b) -> {
                int cmp = Double.compare(shikigamiWeightForEntity(a), shikigamiWeightForEntity(b));
                if (cmp != 0) return cmp;
                return a.getUUID().compareTo(b.getUUID());
            });
            Entity victim = candidates.get(0);
            victim.getPersistentData().putBoolean("flag_despawn", true);
        }
    }

    private static void despawnAllCopiedShikigami(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) return;
        double friend = player.getPersistentData().getDouble("friend_num");
        if (friend == 0.0D) return;
        boolean despawned = false;
        for (Entity candidate : level.getEntities(player, player.getBoundingBox().inflate(256.0D), e -> isActiveTenShadowsEntityFor(player, e, friend))) {
            candidate.getPersistentData().putBoolean("flag_despawn", true);
            despawned = true;
        }
        if (despawned) {
            player.getPersistentData().putDouble("NUM_TenShadowsTechnique", 0.0D);
            clearCopiedTenShadowsPending(player, null);
        }
    }

    private static void prepareCopiedTenShadowsState(ServerPlayer player, CompoundTag rec) {
        if (player == null || rec == null || Math.round(rec.getDouble("techniqueId")) != 6) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        for (int i = 1; i <= 14; ++i) {
            String key = "TenShadowsTechnique" + i;
            if (!data.contains(key)) {
                data.putDouble(key, -2.0D);
            }
        }
        allowCopiedTenShadowsTame(data, 1);
        allowCopiedTenShadowsTame(data, 2);
        allowCopiedTenShadowsTame(data, 4);
        allowCopiedTenShadowsTame(data, 6);
        int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
        int tenShadowsNum = tenShadowsTechniqueNumForMove(moveSelectId);
        if (tenShadowsNum > 0) {
            allowCopiedTenShadowsTame(data, tenShadowsNum);
        }
        data.putBoolean("flag_mahoraga", false);
        data.putBoolean("flag_agito", false);
        if (data.getDouble("NUM_TenShadowsTechnique") < 0.0D || data.getDouble("NUM_TenShadowsTechnique") > 2.0D) {
            data.putDouble("NUM_TenShadowsTechnique", 0.0D);
        }
    }


    private static void allowCopiedTenShadowsTame(CompoundTag data, int tenShadowsNum) {
        String key = "TenShadowsTechnique" + tenShadowsNum;
        if (data.getDouble(key) <= -2.0D) {
            data.putDouble(key, 1.0D);
        }
    }

    private static int tenShadowsTechniqueNumForMove(int moveSelectId) {
        return switch (moveSelectId) {
            case 5 -> 1;
            case 6 -> 2;
            case 7 -> 3;
            case 8 -> 4;
            case 9 -> 5;
            case 10 -> 6;
            case 11 -> 7;
            case 12 -> 8;
            case 13 -> 9;
            case 14 -> 10;
            case 15 -> 11;
            case 17 -> 13;
            case 18 -> 14;
            default -> -1;
        };
    }

    public static String cooldownKey(CompoundTag rec) {
        if (rec != null) {
            String recordUuid = rec.getString("recordUuid");
            if (recordUuid != null && !recordUuid.isBlank()) {
                return KEY_COPY_COOLDOWN_UNTIL_PREFIX + recordUuid;
            }
            int techniqueId = (int)Math.round(rec.getDouble("techniqueId"));
            int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
            return KEY_COPY_COOLDOWN_UNTIL_PREFIX + techniqueId + "_" + moveSelectId;
        }
        return KEY_COPY_COOLDOWN_UNTIL_PREFIX + "unknown";
    }

    public static int cooldownRemainingTicks(ServerPlayer player, CompoundTag rec) {
        if (player == null || rec == null) {
            return 0;
        }
        long now = player.level().getGameTime();
        long until = player.getPersistentData().getLong(cooldownKey(rec));
        return until > now ? (int)Math.min(Integer.MAX_VALUE, until - now) : 0;
    }

    public static boolean isOwnedRika(Player owner, Entity target) {
        return isValidCopyStoreRika(owner, target);
    }

    public static boolean handleOwnedRikaCurseLifted(ServerPlayer owner, Entity rika) {
        if (owner == null || rika == null || !AddonGameRules.yutaCopy(owner) || !isActiveYuta(owner)) {
            return false;
        }
        if (!isValidCopyStoreRika(owner, rika) || Math.abs(rika.getPersistentData().getDouble("despawn_flag") - 1.0D) > 0.001D) {
            return false;
        }
        CompoundTag data = owner.getPersistentData();
        if (data.getBoolean(KEY_PURE_LOVE_CLEARED)) {
            return false;
        }
        int removed = resetCopies(owner);
        data.putBoolean(KEY_PURE_LOVE_CLEARED, true);
        if (removed > 0) {
            owner.displayClientMessage(Component.literal("\u00a7d[Rika] Pure Love lifted the curse. Rika's copied techniques were released."), false);
        }
        return true;
    }

    private static void decrementRecordUse(ServerPlayer player, String recordUuid) {
        ListTag store = getStore(player);
        for (int i = 0; i < store.size(); ++i) {
            CompoundTag rec = store.getCompound(i);
            if (!recordUuid.equals(rec.getString("recordUuid"))) continue;
            int remaining = Math.max(0, rec.getInt("usesRemaining") - 1);
            rec.putInt("usesRemaining", remaining);
            if (remaining <= 0) {
                rec.putBoolean("valid", false);
                rec.putString("invalidation", "uses_exhausted");
                if (recordUuid.equals(player.getPersistentData().getString(KEY_SELECTED_RECORD))) {
                    clearSelection(player);
                }
                if (recordUuid.equals(player.getPersistentData().getString(KEY_SUREHIT_RECORD))) {
                    clearSureHit(player);
                }
            }
            player.getPersistentData().put(KEY_STORE, store);
            return;
        }
    }

    private static void invalidateRecord(ServerPlayer player, String recordUuid, String reason) {
        ListTag store = getStore(player);
        for (int i = 0; i < store.size(); ++i) {
            CompoundTag rec = store.getCompound(i);
            if (!recordUuid.equals(rec.getString("recordUuid"))) continue;
            rec.putBoolean("valid", false);
            rec.putString("invalidation", reason);
            player.getPersistentData().put(KEY_STORE, store);
            if (recordUuid.equals(player.getPersistentData().getString(KEY_SELECTED_RECORD))) {
                clearSelection(player);
            }
            if (recordUuid.equals(player.getPersistentData().getString(KEY_SUREHIT_RECORD))) {
                clearSureHit(player);
            }
            return;
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            player.getPersistentData().putLong(KEY_JOIN_TICK, player.level().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide || !(event.player instanceof ServerPlayer player)) return;
        if (!AddonGameRules.yutaCopy(player)) {
            return;
        }
        claimNearbyPlayerLimb(player);
        RikaCursedToolStorage.tickSelection(player);
        if (isActiveYuta(player)) {
            cleanupVanillaPlayerCopy(player);
            validateSelectedCopyAnchor(player, false);
            tickCopiedRuntimeState(player);
            tickCopiedTenShadowsCooldown(player);
        }
        if (!hasValidYutaDomain(player) && !inPostLoginGrace(player)) {
            cleanupDomainSwords(player);
        }
        if (isActiveYuta(player) && !hasValidRikaOrDomain(player) && !inPostLoginGrace(player)) {
            despawnAllCopiedShikigami(player);
        }
        boolean hasLifted = false;
        CompoundTag data = player.getPersistentData();
        boolean hadLifted = data.getBoolean(KEY_HAD_CURSE_LIFTED);
        if (hasLifted && !hadLifted && !data.getBoolean(KEY_PURE_LOVE_CLEARED)) {
            data.put(KEY_STORE, new ListTag());
            clearSelection(player);
            clearSureHit(player);
            data.putBoolean(KEY_PURE_LOVE_CLEARED, true);
            player.displayClientMessage(Component.literal("§d[Rika] Pure Love lifted the curse. Rika's old copy store was released."), false);
        }
        data.putBoolean(KEY_HAD_CURSE_LIFTED, hasLifted);
    }

    private static void tickCopiedTenShadowsCooldown(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        String recordUuid = data.getString(KEY_TEN_SHADOWS_PENDING_RECORD);
        if (recordUuid == null || recordUuid.isBlank()) return;
        int tenShadowsNum = data.getInt(KEY_TEN_SHADOWS_PENDING_NUM);
        if (tenShadowsNum <= 0) {
            clearCopiedTenShadowsPending(player, recordUuid);
            return;
        }
        if (isCopiedTenShadowsActive(player, tenShadowsNum)) {
            data.putBoolean(KEY_TEN_SHADOWS_PENDING_SEEN, true);
            return;
        }
        if (!data.getBoolean(KEY_TEN_SHADOWS_PENDING_SEEN) && data.getDouble("skill") != 0.0D) {
            return;
        }
        for (CompoundTag rec : validRecords(player)) {
            if (!recordUuid.equals(rec.getString("recordUuid"))) continue;
            long now = player.level().getGameTime();
            player.getPersistentData().putLong(cooldownKey(rec), now + (long)effectiveCopyCooldownTicks(player, rec));
            clearCopiedTenShadowsPending(player, recordUuid);
            return;
        }
        clearCopiedTenShadowsPending(player, recordUuid);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onItemToss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !AddonGameRules.yutaDomainSword(player) || !isAddonDomainSword(event.getEntity().getItem())) {
            return;
        }
        event.getEntity().discard();
    }

    private static void cleanupDomainSwords(ServerPlayer player) {
        boolean changed = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); ++i) {
            if (isAddonDomainSword(player.getInventory().getItem(i))) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (isAddonDomainSword(player.getMainHandItem())) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            changed = true;
        }
        if (isAddonDomainSword(player.getOffhandItem())) {
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }
    }

    private static void claimNearbyPlayerLimb(ServerPlayer player) {
        if (!isYuta(player) || !(player.level() instanceof ServerLevel level) || !AddonGameRules.yutaLimbCopy(player)) return;
        for (Entity entity : level.getEntities(player, player.getBoundingBox().inflate(1.7D), e -> e.getPersistentData().getBoolean(ITEM_PLAYER_LIMB_PENDING))) {
            CompoundTag data = entity.getPersistentData();
            String part = data.getString("copy_" + ITEM_PART);
            if (!isArmPart(part)) {
                clearPendingLimbCopyData(data);
                continue;
            }
            if (isSelfLimbSource(player, entity, data)) {
                clearPendingLimbCopyData(data);
                continue;
            }
            ItemStack stack = createLimbCopyItemFromPending(player, data, rollHandDropChance(player));
            if (player.getInventory().add(stack)) {
                player.displayClientMessage(Component.literal("§d[Rika] Collected " + stack.getHoverName().getString() + " from severed limb."), true);
                level.playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6F, 1.2F);
                level.sendParticles(ParticleTypes.ENCHANT, entity.getX(), entity.getY() + 0.3D, entity.getZ(), 18, 0.25D, 0.25D, 0.25D, 0.04D);
                if (stack.getOrCreateTag().getBoolean(ITEM_NPC_LIMB_SOURCE)) {
                    markClaimedNpcCopySource(player, stack.getOrCreateTag().getString(ITEM_SOURCE_UUID));
                }
                entity.discard();
            }
            return;
        }
    }

    private static boolean isSelfLimbSource(ServerPlayer player, Entity entity, CompoundTag data) {
        if (player == null) {
            return false;
        }
        if (entity instanceof SeveredLimbEntity limb && limb.getOwnerUUID().isPresent() && player.getUUID().equals(limb.getOwnerUUID().get())) {
            return true;
        }
        if (data != null) {
            String source = data.getString("copy_" + ITEM_SOURCE_UUID);
            if (!source.isBlank()) {
                try {
                    return player.getUUID().equals(UUID.fromString(source));
                } catch (Exception ignored) {
                }
            }
        }
        return false;
    }

    private static void clearPendingLimbCopyData(CompoundTag data) {
        if (data == null) {
            return;
        }
        data.remove(ITEM_PLAYER_LIMB_PENDING);
        for (String key : new ArrayList<String>(data.getAllKeys())) {
            if (key.startsWith("copy_")) {
                data.remove(key);
            }
        }
    }

    public static void bridgeAuthenticMutualLove(LevelAccessor world, double x, double y, double z, Entity entity) {
        if (!(entity instanceof ServerPlayer player) || !AddonGameRules.yutaCopy(player) || !AddonGameRules.yutaDomainSword(player)) return;
        if (Math.abs(entity.getPersistentData().getDouble("skill_domain") - 5.0D) > 0.001D) return;
        Optional<CompoundTag> selectedSureHit = sureHitRecord(player);
        if (selectedSureHit.isEmpty()) return;
        CompoundTag rec = selectedSureHit.get();
        double skill = rec.getDouble("skill");
        if (!(skill % 100.0D <= 20.0D && skill >= 100.0D) || (skill >= 500.0D && skill < 600.0D)) return;
        CompoundTag data = entity.getPersistentData();
        double oldDomain = data.getDouble("skill_domain");
        double oldSkill = data.getDouble("skill");
        double oldCooldown = data.getDouble("COOLDOWN_TICKS");
        boolean hadBridgeActive = data.contains(KEY_DOMAIN_SUREHIT_BRIDGE_ACTIVE);
        boolean oldBridgeActive = data.getBoolean(KEY_DOMAIN_SUREHIT_BRIDGE_ACTIVE);
        boolean hadBridgeTechnique = data.contains(KEY_DOMAIN_SUREHIT_BRIDGE_TECHNIQUE);
        double oldBridgeTechnique = data.getDouble(KEY_DOMAIN_SUREHIT_BRIDGE_TECHNIQUE);
        boolean hadBridgeSkill = data.contains(KEY_DOMAIN_SUREHIT_BRIDGE_SKILL);
        double oldBridgeSkill = data.getDouble(KEY_DOMAIN_SUREHIT_BRIDGE_SKILL);
        boolean hadNoCeCharge = data.contains(KEY_DOMAIN_SUREHIT_NO_CE_CHARGE);
        boolean oldNoCeCharge = data.getBoolean(KEY_DOMAIN_SUREHIT_NO_CE_CHARGE);
        final boolean[] hadPowerSnapshot = new boolean[1];
        final double[] oldCursePower = new double[1];
        final double[] oldCursePowerChange = new double[1];
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).ifPresent(vars -> {
            hadPowerSnapshot[0] = true;
            oldCursePower[0] = vars.PlayerCursePower;
            oldCursePowerChange[0] = vars.PlayerCursePowerChange;
        });
        if (isCopiedTenShadowsRecord(rec)) {
            prepareCopiedTenShadowsState(player, rec);
        }
        try {
            data.putBoolean(KEY_DOMAIN_SUREHIT_BRIDGE_ACTIVE, true);
            data.putDouble(KEY_DOMAIN_SUREHIT_BRIDGE_TECHNIQUE, rec.getDouble("techniqueId"));
            data.putDouble(KEY_DOMAIN_SUREHIT_BRIDGE_SKILL, skill);
            data.putBoolean(KEY_DOMAIN_SUREHIT_NO_CE_CHARGE, true);
            data.putDouble("skill", skill);
            data.putDouble("COOLDOWN_TICKS", rec.getDouble("COOLDOWN_TICKS"));
            data.putDouble("skill_domain", Math.floor(skill / 100.0D));
            DomainActiveProcedure.execute(world, x, y, z, entity);
            emitYutaSureHitSupplementalVfx(world, player, rec);
        } finally {
            data.putDouble("skill_domain", oldDomain);
            data.putDouble("skill", oldSkill);
            data.putDouble("COOLDOWN_TICKS", oldCooldown);
            if (hadPowerSnapshot[0]) {
                player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).ifPresent(vars -> {
                    vars.PlayerCursePower = oldCursePower[0];
                    vars.PlayerCursePowerChange = oldCursePowerChange[0];
                    vars.syncPlayerVariables((Entity)player);
                });
            }
            if (hadBridgeActive) {
                data.putBoolean(KEY_DOMAIN_SUREHIT_BRIDGE_ACTIVE, oldBridgeActive);
            } else {
                data.remove(KEY_DOMAIN_SUREHIT_BRIDGE_ACTIVE);
            }
            if (hadBridgeTechnique) {
                data.putDouble(KEY_DOMAIN_SUREHIT_BRIDGE_TECHNIQUE, oldBridgeTechnique);
            } else {
                data.remove(KEY_DOMAIN_SUREHIT_BRIDGE_TECHNIQUE);
            }
            if (hadBridgeSkill) {
                data.putDouble(KEY_DOMAIN_SUREHIT_BRIDGE_SKILL, oldBridgeSkill);
            } else {
                data.remove(KEY_DOMAIN_SUREHIT_BRIDGE_SKILL);
            }
            if (hadNoCeCharge) {
                data.putBoolean(KEY_DOMAIN_SUREHIT_NO_CE_CHARGE, oldNoCeCharge);
            } else {
                data.remove(KEY_DOMAIN_SUREHIT_NO_CE_CHARGE);
            }
        }
    }

    private static void emitYutaSureHitSupplementalVfx(LevelAccessor world, ServerPlayer player, CompoundTag rec) {
        if (!(world instanceof ServerLevel level) || player == null || rec == null) {
            return;
        }
        if (!AddonGameRules.yutaSureHitShrineVfx(player)) {
            return;
        }
        if (Math.round(rec.getDouble("techniqueId")) != 1L) {
            return;
        }
        if (!SlashVfxPolicy.isCadenceTick(level.getGameTime())) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        double radiusMul = data.getDouble("jjkbrp_radius_multiplier");
        if (Math.abs(radiusMul) < 1.0E-4) {
            radiusMul = 1.0D;
        }
        double baseRadius = data.contains("jjkbrp_base_domain_radius") ? data.getDouble("jjkbrp_base_domain_radius") : DomainAddonUtils.getActualDomainRadius(world, data);
        double normalizedRadiusMul = SlashVfxPolicy.normalizedRadiusMul(radiusMul);
        double range = SlashVfxPolicy.scaledRange(baseRadius, radiusMul);
        Vec3 center = DomainAddonUtils.getDomainCenter((Entity)player);
        SlashVfxEmitter.emitScaledSlash(level, center, range, normalizedRadiusMul);
    }


    public static double runtimeSkill(double techniqueId) {
        return runtimeSkill(techniqueId, 5);
    }

    public static double runtimeSkill(double techniqueId, int moveSelectId) {
        int id = (int)Math.round(techniqueId);
        int select = moveSelectId;
        int base;
        switch (id) {
            case 1: base = 100; break;
            case 2: base = 200; break;
            case 3: base = 300; break;
            case 4: base = 400; break;
            case 5: base = 500; break;
            case 6: base = 600; break;
            case 7: base = 1000; break;
            case 80: base = 800; break;
            case 8: base = 1900; break;
            case 9: base = 1500; break;
            case 10: base = 2000; break;
            case 11: base = 1100; break;
            case 120: base = 1200; break;
            case 130: base = 1300; break;
            case 140: base = 1400; break;
            case 12:
            case 18: base = 1800; break;
            case 13: base = 3800; break;
            case 14: base = 1700; break;
            case 15: base = 3900; break;
            case 16: base = 2400; break;
            case 17: base = 900; break;
            case 19: base = 700; break;
            case 21: base = 2100; break;
            case 22: base = 2200; break;
            case 23: base = 2300; break;
            case 25: base = 2500; break;
            case 26: base = 2600; break;
            case 27: base = 2700; break;
            case 28: base = 2800; break;
            case 29: base = 2900; break;
            case 30: base = 3000; break;
            case 31: base = 3100; break;
            case 32: base = 3200; break;
            case 33: base = 3300; break;
            case 34: base = 3400; break;
            case 35: base = 3500; break;
            case 36: base = 3600; break;
            case 37: base = 3700; break;
            case 41: base = 4100; break;
            case 42: base = 4200; break;
            case 43: base = 4300; break;
            case 44: base = 4400; break;
            case 46: base = 4600; break;
            default: base = id * 100; break;
        }
        return base + select;
    }

    public static double defaultCooldown(double techniqueId) {
        return defaultCooldown(techniqueId, 5);
    }

    public static double defaultCooldown(double techniqueId, int moveSelectId) {
        int id = (int)Math.round(techniqueId);
        double base;
        if (id == 2 || id == 4 || id == 15) {
            base = 360.0D;
        } else if (id == 1 || id == 6 || id == 10) {
            base = 260.0D;
        } else {
            base = 240.0D;
        }
        if (moveSelectId == 15) {
            base = Math.max(base, 500.0D);
        }
        return Math.max(base, MIN_COPY_COOLDOWN_TICKS);
    }

    public static double defaultCost(double techniqueId) {
        return defaultCost(techniqueId, 5);
    }

    public static double defaultCost(double techniqueId, int moveSelectId) {
        double base = Math.max(defaultCooldown(techniqueId, moveSelectId) * COPY_CE_COST_MULTIPLIER / 2.0D, MIN_COPY_CE_COST);
        if (moveSelectId == 15) {
            base = Math.max(base, 450.0D);
        }
        return base;
    }

    public static int effectiveCopyCooldownTicks(ServerPlayer player, CompoundTag rec) {
        if (rec == null) {
            return 1;
        }
        return Math.max(1, (int)Math.round(normalizedCooldown(rec) * AddonGameRules.percent(player, AddonGameRules.YUTA_COPY_COOLDOWN_PERCENT, 100)));
    }

    public static double effectiveCopyCost(ServerPlayer player, CompoundTag rec) {
        if (rec == null) {
            return 0.0D;
        }
        return normalizedCost(rec) * AddonGameRules.percent(player, AddonGameRules.YUTA_COPY_COST_PERCENT, 100);
    }

    private static int normalizedCooldown(CompoundTag rec) {
        double techniqueId = rec.getDouble("techniqueId");
        int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
        return (int)Math.round(Math.max(rec.contains("COOLDOWN_TICKS") ? rec.getDouble("COOLDOWN_TICKS") : 0.0D, defaultCooldown(techniqueId, moveSelectId)));
    }

    private static double normalizedCost(CompoundTag rec) {
        double techniqueId = rec.getDouble("techniqueId");
        int moveSelectId = rec.contains("moveSelectId") ? rec.getInt("moveSelectId") : 5;
        return Math.max(rec.contains("cost") ? rec.getDouble("cost") : 0.0D, defaultCost(techniqueId, moveSelectId));
    }

    public static String displayName(double techniqueId, String sourceName) {
        return displayName(techniqueId, moveName(techniqueId, 5), sourceName);
    }

    public static String displayName(double techniqueId, String moveName, String sourceName) {
        String name = techniqueName(techniqueId) + ": " + (moveName == null || moveName.isBlank() ? "Move" : moveName);
        return name + (sourceName == null || sourceName.isBlank() ? "" : " (" + sourceName + ")");
    }

    public static String techniqueName(double techniqueId) {
        int id = (int)Math.round(techniqueId);
        return switch (id) {
            case 1 -> "Shrine";
            case 2 -> "Limitless";
            case 3 -> "Cursed Speech";
            case 4 -> "Disaster Flames";
            case 5 -> "Copy";
            case 6 -> "Ten Shadows";
            case 7 -> "Blood Manipulation";
            case 8 -> "Projection Sorcery";
            case 9 -> "Idle Transfiguration";
            case 10 -> "Boogie Woogie";
            case 11 -> "Black Bird Manipulation";
            case 12 -> "Cursed Spirit Manipulation";
            case 13 -> "Sky Manipulation";
            case 14 -> "Comedian";
            case 15 -> "Construction";
            case 16 -> "Ice Formation";
            case 17 -> "Star Rage";
            case 18 -> "Cursed Spirit Manipulation";
            case 19 -> "Mythical Beast Amber";
            case 21 -> "Yuji Combat";
            case 22 -> "Jinichi Technique";
            case 23 -> "Kurourushi";
            case 25 -> "Smallpox Deity";
            case 26 -> "Ogi Swordsmanship";
            case 27 -> "Judgeman";
            case 28 -> "Angel";
            case 29 -> "Idle Death Gamble";
            case 30 -> "Miguel";
            case 31 -> "New Shadow Style";
            case 32 -> "Chojuro Technique";
            case 33 -> "Puppet Manipulation";
            case 34 -> "Straw Doll Technique";
            case 35 -> "Moon Dregs";
            case 36 -> "Tool Manipulation";
            case 37 -> "Dhruv Shikigami";
            case 41 -> "Anti-Gravity System";
            case 42 -> "Cursed Combat";
            case 43 -> "Rozetsu Technique";
            case 44 -> "Contractual Re-Creation";
            case 46 -> "Ranta Technique";
            case 80 -> "Dagon";
            case 120 -> "Granite Blast";
            case 130 -> "Ratio Technique";
            case 140 -> "Disaster Plants";
            default -> "CT " + id;
        };
    }

    private static boolean isHeadPart(String partName) {
        if (partName == null || partName.isBlank()) return false;
        LimbType type = LimbType.fromName(partName.toLowerCase());
        return type == LimbType.HEAD || partName.toLowerCase().contains("head");
    }

    private static String prettyPart(String partName) {
        if (partName == null || partName.isBlank()) return "Limb";
        String[] words = partName.toLowerCase().split("_");
        StringBuilder builder = new StringBuilder();
        for (String word : words) {
            if (word.isBlank()) continue;
            if (builder.length() > 0) builder.append(' ');
            builder.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return builder.length() == 0 ? "Limb" : builder.toString();
    }

    public static List<MoveInfo> copyableMoves(double techniqueId) {
        int id = (int)Math.round(techniqueId);
        ArrayList<MoveInfo> moves = new ArrayList<>();
        int[] whitelist = switch (id) {
            case 1 -> new int[]{6, 5, 7};
            case 2 -> new int[]{6, 7, 15, 8};
            case 3 -> new int[]{5, 6, 7, 8, 9};
            case 4 -> new int[]{5, 6, 7, 8, 9, 15};
            case 5 -> new int[]{5, 6, 7};
            case 6 -> new int[]{5, 6, 8, 9, 10, 11, 12, 13, 14, 15};
            case 7 -> new int[]{5, 6, 7, 8, 9, 16, 18, 19};
            case 8 -> new int[]{5, 7, 10, 15, 16};
            case 9 -> new int[]{5, 6, 7, 8, 9, 10, 15, 16};
            case 10 -> new int[]{5, 6, 7, 15};
            case 11 -> new int[]{5};
            case 12, 18 -> new int[]{15, 16};
            case 13 -> new int[]{10};
            case 14 -> new int[]{5, 6, 10, 15};
            case 15 -> new int[]{5, 6, 7, 8, 9, 12, 14, 15};
            case 16 -> new int[]{5, 6, 8, 9};
            case 17 -> new int[]{5, 6, 10, 15};
            case 19 -> new int[]{5, 10, 15, 16, 17};
            case 21 -> new int[]{5, 6, 8, 13, 14, 18, 19};
            case 22 -> new int[]{4, 5, 6, 7, 8, 10};
            case 23 -> new int[]{4, 5, 6, 7, 8};
            case 25 -> new int[]{5, 6};
            case 26 -> new int[]{5, 11, 12, 13, 14, 15, 19};
            case 27 -> new int[]{5, 6, 7, 8, 9, 10, 11, 19};
            case 28 -> new int[]{15};
            case 29 -> new int[]{4, 5, 6, 7};
            case 30 -> new int[]{5, 6};
            case 31 -> new int[]{5, 7};
            case 32 -> new int[]{5, 9, 10};
            case 33 -> new int[]{6, 10, 15};
            case 34 -> new int[]{5, 6, 7};
            case 35 -> new int[]{5};
            case 36 -> new int[]{5, 6, 10};
            case 37 -> new int[]{5, 6, 10};
            case 41 -> new int[]{5, 10};
            case 42 -> new int[]{3, 4, 5, 6};
            case 43 -> new int[]{3, 4, 5, 6, 7};
            case 44 -> new int[]{5, 10, 11, 15};
            case 46 -> new int[]{10};
            case 80 -> new int[]{5, 6, 7, 9, 10};
            case 120 -> new int[]{5, 6};
            case 130 -> new int[]{5, 6, 7, 10};
            case 140 -> new int[]{5, 6, 10, 15};
            default -> new int[]{5, 6, 7};
        };
        for (int selectId : whitelist) {
            String name = moveName(techniqueId, selectId);
            if (isBannedCopiedTenShadowsMove(techniqueId, selectId) || isDomainMove(techniqueId, selectId, name)) continue;
            moves.add(new MoveInfo(selectId, name));
            if (id != 1 && id != 2 && id != 4 && id != 6 && moves.size() >= 5) {
                break;
            }
        }
        return moves;
    }

    private static boolean isDomainMove(double techniqueId, int selectId, String name) {
        String lower = name == null ? "" : name.toLowerCase();
        return selectId >= 20 || lower.contains("domain") || lower.contains("authentic mutual love") || lower.contains("malevolent shrine") || lower.contains("infinite void");
    }

    public static String moveName(double techniqueId, int moveSelectId) {
        return switch ((int)Math.round(techniqueId)) {
            case 1 -> switch (moveSelectId) { case 5 -> "Dismantle"; case 6 -> "Cleave"; case 7 -> "Fuga"; case 15 -> "Maximum Output"; default -> "Shrine Move " + moveSelectId; };
            case 2 -> switch (moveSelectId) { case 5 -> "Infinity"; case 6 -> "Blue"; case 7 -> "Red"; case 8 -> "Blue Strike"; case 15 -> "Hollow Purple"; default -> "Limitless Move " + moveSelectId; };
            case 3 -> switch (moveSelectId) { case 5 -> "Cursed Speech"; default -> "Cursed Speech Move " + moveSelectId; };
            case 4 -> switch (moveSelectId) { case 5 -> "Flame Fire"; case 6 -> "Flame Fire 2"; case 7 -> "Ember Insects"; case 8 -> "Flame Fire 3"; case 9 -> "Flame Fire 4"; case 15 -> "Maximum Meteor"; case 20 -> "Coffin of the Iron Mountain"; default -> "Disaster Flames Move " + moveSelectId; };
            case 5 -> switch (moveSelectId) { case 5 -> "Copied Cursed Speech"; case 6 -> "Dhruv Shikigami"; case 7 -> "Thin Ice Breaker"; default -> "Copy Move " + moveSelectId; };
            case 6 -> tenShadowsWheelMoveName(moveSelectId);
            case 7 -> switch (moveSelectId) { case 5 -> "Slicing Exorcism"; case 6 -> "Convergence"; case 7 -> "Piercing Blood"; case 8 -> "Supernova"; case 9 -> "Flowing Red Scale"; case 16 -> "Blood Wave"; case 18 -> "Wing King"; case 19 -> "Rot Technique"; default -> "Blood Manipulation Move " + moveSelectId; };
            case 8 -> switch (moveSelectId) { case 5 -> "Projection Sorcery"; case 7 -> "Speed Is Power"; case 10 -> "Explode Air"; case 15 -> "Projection Attack"; case 16 -> "Flying Tackle"; default -> "Projection Sorcery Move " + moveSelectId; };
            case 9 -> switch (moveSelectId) { case 5 -> "Idle Transfiguration"; case 6 -> "Soul Hand"; case 7 -> "Polymorphic Gun"; case 8 -> "Body Repel"; case 9 -> "Body Repel Barrage"; case 10 -> "Soul Isomer"; case 15 -> "Instant Spirit Body"; case 16 -> "Mahito Strong Attack"; default -> "Idle Transfiguration Move " + moveSelectId; };
            case 10 -> switch (moveSelectId) { case 5 -> "Boogie Woogie"; case 6 -> "Lariat"; case 7 -> "Consecutive Attacks"; case 15 -> "Todo Black Flash"; default -> "Boogie Woogie Move " + moveSelectId; };
            case 11 -> switch (moveSelectId) { case 5 -> "Bird Strike"; default -> "Black Bird Manipulation Move " + moveSelectId; };
            case 12, 18 -> switch (moveSelectId) { case 5 -> "Cursed Spirit Manipulation"; case 10 -> "Cancel Curse"; case 15 -> "Uzumaki"; case 16 -> "Mini Uzumaki"; case 17 -> "Happy Set 1"; case 18 -> "Happy Set 2"; case 19 -> "Happy Set 3"; default -> "Cursed Spirit Manipulation Move " + moveSelectId; };
            case 13 -> switch (moveSelectId) { case 10 -> "Thin Ice Breaker"; default -> "Sky Manipulation Move " + moveSelectId; };
            case 14 -> switch (moveSelectId) { case 5 -> "Comedian"; case 6 -> "Takaba Kick"; case 10 -> "Look Out"; case 15 -> "Wi-Fi"; default -> "Comedian Move " + moveSelectId; };
            case 15 -> switch (moveSelectId) { case 5 -> "Construction Overhead"; case 6 -> "Liquid Metal Speed"; case 7 -> "Liquid Metal Jump"; case 8 -> "Liquid Arrow"; case 9 -> "Needle"; case 12 -> "Liquid Metal"; case 14 -> "Insect Armor"; case 15 -> "True Sphere"; default -> "Construction Move " + moveSelectId; };
            case 16 -> switch (moveSelectId) { case 5 -> "Ice Spear"; case 6 -> "Ice Formation"; case 8 -> "Frost Calm"; case 9 -> "Icefall"; default -> "Ice Formation Move " + moveSelectId; };
            case 17 -> switch (moveSelectId) { case 5 -> "Garuda Ball"; case 6 -> "Garuda"; case 10 -> "Star Rage"; case 15 -> "Star Rage"; default -> "Star Rage Move " + moveSelectId; };
            case 19 -> switch (moveSelectId) { case 5 -> "Lightning Strike"; case 10 -> "Turn Up The Volume"; case 15 -> "Mythical Beast Amber"; case 16 -> "Ah"; case 17 -> "Energy Wave"; default -> "Mythical Beast Amber Move " + moveSelectId; };
            case 21 -> switch (moveSelectId) { case 5 -> "Divergent Fist"; case 6 -> "Manji Kick"; case 8 -> "Piercing Blood"; case 13 -> "Soul Strike"; case 14 -> "Yuji Black Flash"; case 18 -> "Blood Burst"; case 19 -> "Soul Dismantle"; default -> "Yuji Combat Move " + moveSelectId; };
            case 22 -> switch (moveSelectId) { case 4 -> "Flying Strike"; case 5 -> "Air Shot"; case 6 -> "Air Burst"; case 7 -> "Air Mine"; case 8 -> "Air Volley"; case 10 -> "Maximum Air Shot"; default -> "Jinichi Move " + moveSelectId; };
            case 23 -> switch (moveSelectId) { case 4 -> "Cockroach Swarm"; case 5 -> "Festering Life Sword"; case 6 -> "Roach Wave"; case 7 -> "Roach Rush"; case 8 -> "Roach Guard"; default -> "Kurourushi Move " + moveSelectId; };
            case 25 -> switch (moveSelectId) { case 5 -> "Smallpox Coffin"; case 6 -> "Grave Strike"; default -> "Smallpox Deity Move " + moveSelectId; };
            case 26 -> switch (moveSelectId) { case 5 -> "Blazing Courage"; case 11 -> "Draw Slash"; case 12 -> "Sword Rush"; case 13 -> "Counter Slash"; case 14 -> "Flame Slash"; case 15 -> "Maximum Sword"; case 19 -> "Ogi Finisher"; default -> "Ogi Move " + moveSelectId; };
            case 27 -> switch (moveSelectId) { case 5 -> "Gavel"; case 6 -> "Judgeman"; case 7 -> "Confiscation"; case 8 -> "Evidence"; case 9 -> "Retrial"; case 10 -> "Executioner Sword"; case 11 -> "Court Strike"; case 19 -> "Death Penalty"; default -> "Judgeman Move " + moveSelectId; };
            case 28 -> switch (moveSelectId) { case 15 -> "Jacob's Ladder"; default -> "Angel Move " + moveSelectId; };
            case 29 -> switch (moveSelectId) { case 4 -> "Restless Gambler"; case 5 -> "Private Pure Love Train"; case 6 -> "Door Slam"; case 7 -> "Jackpot Rush"; default -> "Idle Death Gamble Move " + moveSelectId; };
            case 30 -> switch (moveSelectId) { case 5 -> "Rope Feint"; case 6 -> "Rope Counter"; default -> "Miguel Move " + moveSelectId; };
            case 31 -> switch (moveSelectId) { case 5 -> "Simple Domain Slash"; case 7 -> "Batto Sword Drawing"; default -> "New Shadow Style Move " + moveSelectId; };
            case 32 -> switch (moveSelectId) { case 5 -> "Earth Hands"; case 9 -> "Earth Bind"; case 10 -> "Earth Crush"; default -> "Chojuro Move " + moveSelectId; };
            case 33 -> switch (moveSelectId) { case 6 -> "Cursed Corpse"; case 10 -> "Puppet Rush"; case 15 -> "Puppet Stampede"; default -> "Puppet Move " + moveSelectId; };
            case 34 -> switch (moveSelectId) { case 5 -> "Resonance"; case 6 -> "Hairpin"; case 7 -> "Straw Doll Nail"; default -> "Straw Doll Move " + moveSelectId; };
            case 35 -> switch (moveSelectId) { case 5 -> "Moon Dregs"; default -> "Moon Dregs Move " + moveSelectId; };
            case 36 -> switch (moveSelectId) { case 5 -> "Tool Ride"; case 6 -> "Tool Strike"; case 10 -> "Tool Barrage"; default -> "Tool Manipulation Move " + moveSelectId; };
            case 37 -> switch (moveSelectId) { case 5 -> "Shikigami Track"; case 6 -> "Shikigami Orbit"; case 10 -> "Dhruv Domain Track"; default -> "Dhruv Move " + moveSelectId; };
            case 41 -> switch (moveSelectId) { case 5 -> "Anti-Gravity"; case 10 -> "Gravity Crush"; default -> "Anti-Gravity Move " + moveSelectId; };
            case 42 -> switch (moveSelectId) { case 3 -> "Quick Strike"; case 4 -> "Knockback Strike"; case 5 -> "Combat Rush"; case 6 -> "Heavy Combo"; default -> "Cursed Combat Move " + moveSelectId; };
            case 43 -> switch (moveSelectId) { case 3 -> "Rozetsu Slash"; case 4 -> "Rozetsu Rush"; case 5 -> "Shikigami Vessel"; case 6 -> "Rozetsu Bind"; case 7 -> "Rozetsu Burst"; default -> "Rozetsu Move " + moveSelectId; };
            case 44 -> switch (moveSelectId) { case 5 -> "Receipt Summon"; case 10 -> "Contract Drop"; case 11 -> "Truck Receipt"; case 15 -> "House Drop"; default -> "Reggie Move " + moveSelectId; };
            case 46 -> switch (moveSelectId) { case 10 -> "Paralysis Glare"; default -> "Ranta Move " + moveSelectId; };
            case 80 -> switch (moveSelectId) { case 5 -> "Death Swarm"; case 6 -> "Shikigami Fish"; case 7 -> "Water Surge"; case 9 -> "Ocean Current"; case 10 -> "Death Swarm Barrage"; default -> "Dagon Move " + moveSelectId; };
            case 120 -> switch (moveSelectId) { case 5 -> "Granite Blast"; case 6 -> "Granite Burst"; default -> "Granite Blast Move " + moveSelectId; };
            case 130 -> switch (moveSelectId) { case 5 -> "Ratio Strike"; case 6 -> "Ratio Combo"; case 7 -> "Collapse"; case 10 -> "Overtime"; default -> "Ratio Technique Move " + moveSelectId; };
            case 140 -> switch (moveSelectId) { case 5 -> "Cursed Bud"; case 6 -> "Wood Root"; case 10 -> "Flower Field"; case 15 -> "Disaster Plant Burst"; default -> "Disaster Plants Move " + moveSelectId; };
            default -> techniqueName(techniqueId) + " Move " + moveSelectId;
        };
    }

    public static String tenShadowsWheelMoveName(int moveSelectId) {
        return switch (moveSelectId) {
            case 5 -> "Divine Dog White";
            case 6 -> "Divine Dog Black";
            case 7 -> "Divine Dog Totality";
            case 8 -> "Nue";
            case 9 -> "Great Serpent";
            case 10 -> "Toad";
            case 11 -> "Max Elephant";
            case 12 -> "Rabbit Escape";
            case 13 -> "Round Deer";
            case 14 -> "Piercing Ox";
            case 15 -> "Tiger Funeral";
            case 17 -> "Merged Beast Agito";
            case 18 -> "Eight-Handled Sword Divergent Sila Divine General Mahoraga";
            default -> "Ten Shadows Move " + moveSelectId;
        };
    }

    public record MoveInfo(int selectId, String name) {
    }

    public static boolean isVanillaHardcodedCopySelect(double selectId) {
        int id = (int)Math.round(selectId);
        return id == 5 || id == 6 || id == 7;
    }

    public static boolean isVanillaHardcodedCopyRuntime(double skill) {
        int id = (int)Math.round(skill);
        return id == 505 || id == 506 || id == 507;
    }

    public static boolean sanitizeVanillaHardcodedCopyState(ServerPlayer player) {
        JujutsucraftModVariables.PlayerVariables vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(new JujutsucraftModVariables.PlayerVariables());
        CompoundTag data = player.getPersistentData();
        boolean changed = false;
        boolean copiedRuntimeActive = data.getBoolean(KEY_COPY_RUNTIME_ACTIVE)
            && data.getDouble("skill") != 0.0D
            && Math.abs(data.getDouble(KEY_COPY_RUNTIME_SKILL) - data.getDouble("skill")) <= 0.001D;
        if (!copiedRuntimeActive && isVanillaHardcodedCopySelect(vars.PlayerSelectCurseTechnique)) {
            vars.PlayerSelectCurseTechnique = 0.0D;
            vars.PlayerSelectCurseTechniqueName = Component.translatable("jujutsu.technique.attack1").getString();
            vars.PlayerSelectCurseTechniqueCost = 0.0D;
            vars.PlayerSelectCurseTechniqueCostOrgin = 0.0D;
            vars.PassiveTechnique = false;
            vars.PhysicalAttack = true;
            vars.OverlayCost = "";
            vars.OverlayCursePower = "";
            changed = true;
        }
        if (!copiedRuntimeActive && isVanillaHardcodedCopyRuntime(data.getDouble("skill")) && Math.abs(data.getDouble(KEY_SELECTED) - data.getDouble("skill")) > 0.001D) {
            data.putDouble("skill", 0.0D);
            data.putDouble("effect", 0.0D);
            data.putDouble("COOLDOWN_TICKS", 0.0D);
            data.putBoolean("PRESS_Z", false);
            changed = true;
        }
        if (changed) {
            vars.syncPlayerVariables(player);
        }
        return changed;
    }

    public static void cleanupVanillaPlayerCopy(ServerPlayer player) {
        if (player == null || !isActiveYuta(player)) {
            return;
        }
        sanitizeVanillaHardcodedCopyState(player);
        boolean inventoryChanged = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); ++i) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(JujutsucraftModItems.COPIED_CURSED_TECHNIQUE.get()) || stack.is(JujutsucraftModItems.LOUDSPEAKER.get())) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
                inventoryChanged = true;
            } else if (stack.is(JujutsucraftModItems.SWORD_OKKOTSU_YUTA.get())) {
                clearVanillaCopiedNbt(stack);
            }
        }
        if (player.getMainHandItem().is(JujutsucraftModItems.LOUDSPEAKER.get())) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            inventoryChanged = true;
        }
        if (player.getOffhandItem().is(JujutsucraftModItems.LOUDSPEAKER.get())) {
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            inventoryChanged = true;
        }
        clearVanillaCopiedNbt(player.getMainHandItem());
        clearVanillaCopiedNbt(player.getOffhandItem());
        for (ItemStack armor : player.getArmorSlots()) {
            clearVanillaCopiedNbt(armor);
        }
        if (inventoryChanged) {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }
        revokeAdvancement(player, "jujutsucraft:skill_copy_cursed_speech");
        revokeAdvancement(player, "jujutsucraft:skill_copy_dhruv_lakdawalla");
        revokeAdvancement(player, "jujutsucraft:skill_copy_takako_uro");
    }

    private static void clearVanillaCopiedNbt(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) return;
        CompoundTag tag = stack.getOrCreateTag();
        tag.remove("skill");
        tag.remove("effect");
        tag.remove("COOLDOWN_TICKS");
        tag.remove("SHIKIGAMI_NAME");
        tag.remove("SHIKIGAMI_HP");
        tag.remove("Used");
        tag.remove("used_item");
    }

    private static void revokeAdvancement(ServerPlayer player, String id) {
        try {
            Advancement adv = player.server.getAdvancements().getAdvancement(new ResourceLocation(id));
            if (adv == null) return;
            AdvancementProgress progress = player.getAdvancements().getOrStartProgress(adv);
            if (!progress.isDone()) return;
            for (String criteria : progress.getCompletedCriteria()) {
                player.getAdvancements().revoke(adv, criteria);
            }
        } catch (Exception ex) {
        }
    }

    private static boolean hasAdvancement(ServerPlayer player, String id) {
        try {
            Advancement adv = player.server.getAdvancements().getAdvancement(new ResourceLocation(id));
            if (adv == null) return false;
            AdvancementProgress progress = player.getAdvancements().getOrStartProgress(adv);
            return progress.isDone();
        } catch (Exception ex) {
            return false;
        }
    }

    private enum SeverEventState {
        UNKNOWN,
        ACTIVE,
        REGROWN,
        DEAD
    }

    private record Candidate(double techniqueId, int moveSelectId, String moveName, String slot) {
        double runtimeSkill() {
            return YutaCopyStore.runtimeSkill(this.techniqueId, this.moveSelectId);
        }
    }
}

