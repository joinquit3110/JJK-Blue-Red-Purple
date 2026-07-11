package net.mcreator.jujutsucraft.addon;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "jjkblueredpurple", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AddonGlowManager {
    private static final String KEY_ACTIVE = "jjkbrp_colored_glow_active";
    private static final String KEY_PREVIOUS_TEAM = "jjkbrp_colored_glow_previous_team";
    private static final String KEY_PREVIOUS_GLOWING = "jjkbrp_colored_glow_previous_glowing";
    private static final String KEY_UNTIL = "jjkbrp_colored_glow_until";
    private static final String KEY_PRIORITY = "jjkbrp_colored_glow_priority";
    private static final String KEY_TEAM = "jjkbrp_colored_glow_team";
    private static final String KEY_CLIENT_ONLY = "jjkbrp_colored_glow_client_only";
    private static final String TEAM_PREFIX = "jjkbrpg_";
    private static final String VISUAL_TEAM_PREFIX = "jjkbrpv_";

    private static final Scoreboard VISUAL_SCOREBOARD = new Scoreboard();
    private static final Map<ChatFormatting, PlayerTeam> VISUAL_TEAMS = new EnumMap<>(ChatFormatting.class);
    private static final Map<UUID, Set<String>> SENT_VISUAL_TEAMS = new HashMap<>();

    private static final int PRIORITY_DEBUG = 5;
    private static final int PRIORITY_TODO_TARGET = 20;
    private static final int PRIORITY_TACTICAL = 40;
    private static final int PRIORITY_IFRAME = 80;
    private static final int PRIORITY_BLACK_FLASH = 100;

    private AddonGlowManager() {
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        SENT_VISUAL_TEAMS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT_VISUAL_TEAMS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        resetViewerVisualTeams(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        resetViewerVisualTeams(event.getEntity());
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity living = event.getEntity();
        if (!living.level().isClientSide() && living.getPersistentData().getBoolean(KEY_ACTIVE)) {
            restoreTeam(living, true);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (living == null || living.level().isClientSide()) {
            return;
        }
        CompoundTag data = living.getPersistentData();
        if (!data.getBoolean(KEY_ACTIVE)) {
            return;
        }
        long until = data.getLong(KEY_UNTIL);
        if (until > 0L && living.level() instanceof ServerLevel level && level.getGameTime() >= until) {
            restoreTeam(living, true);
            return;
        }
        if (living.level() instanceof ServerLevel level) {
            refreshActiveGlow(living, level, data);
        }
    }

    public static void applyBlackFlashHitGlow(LivingEntity entity) {
        if (entity == null || !AddonGameRules.coloredGlowBlackFlash(entity)) {
            return;
        }
        apply(entity, ChatFormatting.DARK_RED, 36, PRIORITY_BLACK_FLASH);
    }

    public static void applyIframeGlow(LivingEntity entity, int ticks) {
        if (entity == null || ticks <= 0 || !AddonGameRules.coloredGlowIframe(entity)) {
            return;
        }
        apply(entity, ChatFormatting.WHITE, ticks, PRIORITY_IFRAME);
    }

    public static void applyPerfectDefenseGlow(LivingEntity entity, int ticks) {
        if (entity == null || ticks <= 0 || !AddonGameRules.coloredGlowIframe(entity)) {
            return;
        }
        apply(entity, ChatFormatting.WHITE, ticks, PRIORITY_IFRAME);
    }

    public static void applyTodoTargetGlow(Entity ruleSource, LivingEntity target) {
        if (target == null || !AddonGameRules.coloredGlowTodoTarget(ruleSource != null ? ruleSource : target)) {
            return;
        }
        apply(target, ChatFormatting.GREEN, 14, PRIORITY_TODO_TARGET);
    }

    public static void applyTacticalGlow(LivingEntity entity, ChatFormatting color, int ticks) {
        if (entity != null && ticks > 0) {
            applyClientOnly(entity, color == null ? ChatFormatting.WHITE : color, ticks, PRIORITY_TACTICAL);
        }
    }

    public static void clearTacticalGlow(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        if (data.getBoolean(KEY_ACTIVE) && data.getInt(KEY_PRIORITY) == PRIORITY_TACTICAL) {
            restoreTeam(entity, true);
        }
    }

    public static void applyDebugGlow(LivingEntity entity, ChatFormatting color, int ticks) {
        apply(entity, color == null ? ChatFormatting.LIGHT_PURPLE : color, Math.max(1, ticks), PRIORITY_DEBUG);
    }

    public static void clearDebugGlow(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        if (data.getBoolean(KEY_ACTIVE) && data.getInt(KEY_PRIORITY) <= PRIORITY_DEBUG) {
            restoreTeam(entity, true);
        }
    }

    public static void clearIframeGlow(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        if (data.getBoolean(KEY_ACTIVE) && data.getInt(KEY_PRIORITY) == PRIORITY_IFRAME) {
            restoreTeam(entity, true);
        }
    }

    private static void apply(LivingEntity entity, ChatFormatting color, int ticks, int priority) {
        if (entity == null || entity.level().isClientSide() || ticks <= 0 || color == null || color.getColor() == null) {
            return;
        }
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        long now = level.getGameTime();
        if (data.getBoolean(KEY_ACTIVE) && data.getLong(KEY_UNTIL) <= now) {
            restoreTeam(entity, false);
        }
        if (data.getBoolean(KEY_ACTIVE) && data.getLong(KEY_UNTIL) > now && data.getInt(KEY_PRIORITY) > priority) {
            return;
        }
        boolean previousGlowing = data.getBoolean(KEY_ACTIVE)
                ? data.getBoolean(KEY_PREVIOUS_GLOWING) : entity.hasEffect(MobEffects.GLOWING);
        if (data.getBoolean(KEY_CLIENT_ONLY)) {
            restoreTeam(entity, false);
            data = entity.getPersistentData();
        }

        Scoreboard scoreboard = level.getScoreboard();
        String scoreName = entity.getScoreboardName();
        PlayerTeam current = scoreboard.getPlayersTeam(scoreName);
        if (!data.getBoolean(KEY_ACTIVE) || current == null || !isManagedTeam(current)) {
            data.putString(KEY_PREVIOUS_TEAM, current == null ? "" : current.getName());
            data.putBoolean(KEY_PREVIOUS_GLOWING, previousGlowing);
        }

        PlayerTeam glowTeam = ensureTeam(scoreboard, color);
        scoreboard.addPlayerToTeam(scoreName, glowTeam);
        entity.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false));
        data.putBoolean(KEY_ACTIVE, true);
        data.putLong(KEY_UNTIL, now + ticks);
        data.putInt(KEY_PRIORITY, priority);
        data.putString(KEY_TEAM, glowTeam.getName());
    }

    /**
     * Tactical red/green marks must not replace the entity's real server team. The base mod uses that
     * team for faction checks, so a normal scoreboard glow could make revealed NPCs attack their allies.
     */
    private static void applyClientOnly(LivingEntity entity, ChatFormatting color, int ticks, int priority) {
        if (entity == null || entity.level().isClientSide() || ticks <= 0 || color == null
                || color.getColor() == null || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        CompoundTag data = entity.getPersistentData();
        long now = level.getGameTime();
        if (data.getBoolean(KEY_ACTIVE) && data.getLong(KEY_UNTIL) <= now) {
            restoreTeam(entity, false);
        }
        if (data.getBoolean(KEY_ACTIVE) && data.getLong(KEY_UNTIL) > now
                && data.getInt(KEY_PRIORITY) > priority) {
            return;
        }

        boolean previousGlowing = data.getBoolean(KEY_ACTIVE)
                ? data.getBoolean(KEY_PREVIOUS_GLOWING) : entity.hasEffect(MobEffects.GLOWING);
        PlayerTeam visualTeam = visualTeam(color);
        boolean sameVisual = data.getBoolean(KEY_ACTIVE) && data.getBoolean(KEY_CLIENT_ONLY)
                && visualTeam.getName().equals(data.getString(KEY_TEAM));
        if (data.getBoolean(KEY_ACTIVE) && !sameVisual) {
            restoreTeam(entity, false);
        }
        if (!sameVisual) {
            sendVisualMembership(level, visualTeam, entity.getScoreboardName(), true);
            data.putBoolean(KEY_PREVIOUS_GLOWING, previousGlowing);
        }

        entity.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false));
        data.putBoolean(KEY_ACTIVE, true);
        data.putBoolean(KEY_CLIENT_ONLY, true);
        data.putLong(KEY_UNTIL, now + ticks);
        data.putInt(KEY_PRIORITY, priority);
        data.putString(KEY_TEAM, visualTeam.getName());
    }

    private static void refreshActiveGlow(LivingEntity entity, ServerLevel level, CompoundTag data) {
        if (data.getBoolean(KEY_CLIENT_ONLY)) {
            if (entity.tickCount % 20 == 0) {
                PlayerTeam visualTeam = visualTeamByName(data.getString(KEY_TEAM));
                if (visualTeam != null) {
                    sendVisualMembership(level, visualTeam, entity.getScoreboardName(), true);
                }
            }
            refreshGlowEffect(entity, level, data);
            return;
        }
        String teamName = data.getString(KEY_TEAM);
        if (!teamName.isBlank()) {
            Scoreboard scoreboard = level.getScoreboard();
            String scoreName = entity.getScoreboardName();
            PlayerTeam desired = scoreboard.getPlayerTeam(teamName);
            PlayerTeam current = scoreboard.getPlayersTeam(scoreName);
            if (desired != null && current != desired) {
                scoreboard.addPlayerToTeam(scoreName, desired);
            }
        }
        refreshGlowEffect(entity, level, data);
    }

    private static void refreshGlowEffect(LivingEntity entity, ServerLevel level, CompoundTag data) {
        long remaining = data.getLong(KEY_UNTIL) - level.getGameTime();
        if (remaining > 0L) {
            MobEffectInstance currentGlow = entity.getEffect(MobEffects.GLOWING);
            if (currentGlow == null || currentGlow.getDuration() < Math.min(Integer.MAX_VALUE, remaining)) {
                entity.addEffect(new MobEffectInstance(MobEffects.GLOWING,
                        (int) Math.min(Integer.MAX_VALUE, remaining), 0, false, false));
            }
        }
    }

    private static void restoreTeam(LivingEntity entity, boolean removeEffect) {
        if (entity == null || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        Scoreboard scoreboard = level.getScoreboard();
        String scoreName = entity.getScoreboardName();
        CompoundTag data = entity.getPersistentData();
        if (data.getBoolean(KEY_CLIENT_ONLY)) {
            PlayerTeam visualTeam = visualTeamByName(data.getString(KEY_TEAM));
            if (visualTeam != null) {
                sendVisualMembership(level, visualTeam, scoreName, false);
            }
            PlayerTeam realTeam = scoreboard.getPlayersTeam(scoreName);
            if (realTeam != null) {
                for (ServerPlayer viewer : level.players()) {
                    viewer.connection.send(ClientboundSetPlayerTeamPacket.createPlayerPacket(realTeam,
                            scoreName, ClientboundSetPlayerTeamPacket.Action.ADD));
                }
            }
            if (removeEffect && !data.getBoolean(KEY_PREVIOUS_GLOWING)) {
                entity.removeEffect(MobEffects.GLOWING);
            }
            clearState(data);
            return;
        }
        PlayerTeam current = scoreboard.getPlayersTeam(scoreName);
        boolean removedManagedTeam = current != null && isManagedTeam(current);
        if (removedManagedTeam) {
            scoreboard.removePlayerFromTeam(scoreName, current);
        }
        String previous = data.getString(KEY_PREVIOUS_TEAM);
        if (removedManagedTeam && !previous.isBlank()) {
            PlayerTeam previousTeam = scoreboard.getPlayerTeam(previous);
            if (previousTeam != null) {
                scoreboard.addPlayerToTeam(scoreName, previousTeam);
            }
        }
        if (removeEffect && !data.getBoolean(KEY_PREVIOUS_GLOWING)) {
            entity.removeEffect(MobEffects.GLOWING);
        }
        clearState(data);
    }

    private static void clearState(CompoundTag data) {
        data.remove(KEY_ACTIVE);
        data.remove(KEY_PREVIOUS_TEAM);
        data.remove(KEY_PREVIOUS_GLOWING);
        data.remove(KEY_UNTIL);
        data.remove(KEY_PRIORITY);
        data.remove(KEY_TEAM);
        data.remove(KEY_CLIENT_ONLY);
    }

    private static PlayerTeam visualTeam(ChatFormatting color) {
        return VISUAL_TEAMS.computeIfAbsent(color, formatting -> {
            PlayerTeam team = VISUAL_SCOREBOARD.addPlayerTeam(visualTeamName(formatting));
            team.setColor(formatting);
            return team;
        });
    }

    private static PlayerTeam visualTeamByName(String name) {
        if (name == null || !name.startsWith(VISUAL_TEAM_PREFIX)) {
            return null;
        }
        for (ChatFormatting color : ChatFormatting.values()) {
            if (name.equals(visualTeamName(color))) {
                return visualTeam(color);
            }
        }
        return null;
    }

    private static void sendVisualMembership(ServerLevel level, PlayerTeam team, String scoreName,
            boolean add) {
        for (ServerPlayer viewer : level.players()) {
            Set<String> sent = SENT_VISUAL_TEAMS.computeIfAbsent(viewer.getUUID(), ignored -> new HashSet<>());
            if (sent.add(team.getName())) {
                viewer.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team, true));
            }
            viewer.connection.send(ClientboundSetPlayerTeamPacket.createPlayerPacket(team, scoreName,
                    add ? ClientboundSetPlayerTeamPacket.Action.ADD
                            : ClientboundSetPlayerTeamPacket.Action.REMOVE));
        }
    }

    private static void resetViewerVisualTeams(net.minecraft.world.entity.player.Player player) {
        if (!(player instanceof ServerPlayer viewer)) {
            return;
        }
        Set<String> sent = SENT_VISUAL_TEAMS.remove(viewer.getUUID());
        if (sent == null) {
            return;
        }
        for (String name : sent) {
            PlayerTeam team = visualTeamByName(name);
            if (team != null) {
                viewer.connection.send(ClientboundSetPlayerTeamPacket.createRemovePacket(team));
            }
        }
    }

    private static PlayerTeam ensureTeam(Scoreboard scoreboard, ChatFormatting color) {
        String name = teamName(color);
        PlayerTeam team = scoreboard.getPlayerTeam(name);
        if (team == null) {
            team = scoreboard.addPlayerTeam(name);
        }
        team.setColor(color);
        return team;
    }

    private static boolean isManagedTeam(PlayerTeam team) {
        return team != null && team.getName().startsWith(TEAM_PREFIX);
    }

    private static String teamName(ChatFormatting color) {
        return switch (color) {
            case BLACK -> TEAM_PREFIX + "black";
            case DARK_BLUE -> TEAM_PREFIX + "dblue";
            case DARK_GREEN -> TEAM_PREFIX + "dgreen";
            case DARK_AQUA -> TEAM_PREFIX + "daqua";
            case DARK_RED -> TEAM_PREFIX + "dred";
            case DARK_PURPLE -> TEAM_PREFIX + "dpurple";
            case GOLD -> TEAM_PREFIX + "gold";
            case GRAY -> TEAM_PREFIX + "gray";
            case DARK_GRAY -> TEAM_PREFIX + "dgray";
            case BLUE -> TEAM_PREFIX + "blue";
            case GREEN -> TEAM_PREFIX + "green";
            case AQUA -> TEAM_PREFIX + "aqua";
            case RED -> TEAM_PREFIX + "red";
            case LIGHT_PURPLE -> TEAM_PREFIX + "lpurple";
            case YELLOW -> TEAM_PREFIX + "yellow";
            case WHITE -> TEAM_PREFIX + "white";
            default -> TEAM_PREFIX + "lpurple";
        };
    }

    private static String visualTeamName(ChatFormatting color) {
        return VISUAL_TEAM_PREFIX + teamName(color).substring(TEAM_PREFIX.length());
    }
}
