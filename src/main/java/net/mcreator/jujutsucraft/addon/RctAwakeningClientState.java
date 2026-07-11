package net.mcreator.jujutsucraft.addon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Client-side runtime state for the RCT Level 3 awakening light and music.
 */
@OnlyIn(Dist.CLIENT)
public final class RctAwakeningClientState {
    public static final ResourceLocation MUSIC_ID =
            new ResourceLocation("jjkblueredpurple", "near_death.new_song");
    private static final int DEFAULT_TOTAL_TICKS = 1200;
    private static final int DEFAULT_SOUND_TICKS = 1200;
    private static final int SOUND_FADE_TICKS = 60;

    private static boolean active;
    private static int entityId = -1;
    private static int ageTicks;
    private static int totalTicks = DEFAULT_TOTAL_TICKS;
    private static int soundTicks = DEFAULT_SOUND_TICKS;

    private RctAwakeningClientState() {
    }

    public static void start(int targetEntityId, int cutsceneTicks, int musicTicks) {
        entityId = targetEntityId;
        totalTicks = Math.max(1, cutsceneTicks);
        soundTicks = Math.max(totalTicks, musicTicks);
        ageTicks = 0;
        active = true;
        playMusic();
    }

    public static void clientTick() {
        if (!active) {
            return;
        }
        ++ageTicks;
        if (ageTicks > Math.max(totalTicks, soundTicks)) {
            clear();
        }
    }

    public static void clear() {
        active = false;
        entityId = -1;
        ageTicks = 0;
    }

    public static void stop(int targetEntityId) {
        if (!active || (targetEntityId >= 0 && targetEntityId != entityId)) {
            return;
        }
        clear();
    }

    public static boolean isActive() {
        return active && ageTicks <= totalTicks;
    }

    public static boolean isActiveForLocalPlayer() {
        Minecraft mc = Minecraft.getInstance();
        return isActive() && mc.player != null && mc.player.getId() == entityId;
    }

    public static int getAgeTicks() {
        return ageTicks;
    }

    public static int getTotalTicks() {
        return Math.max(1, totalTicks);
    }

    public static float progress() {
        return Mth.clamp((float)ageTicks / (float)Math.max(1, totalTicks), 0.0f, 1.0f);
    }

    private static void playMusic() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getSoundManager() == null) {
            return;
        }
        SoundEvent event = SoundEvent.createVariableRangeEvent(MUSIC_ID);
        mc.getSoundManager().play(new FadingMusicSound(event, soundTicks, SOUND_FADE_TICKS));
    }

    private static final class FadingMusicSound extends AbstractTickableSoundInstance {
        private final int durationTicks;
        private final int fadeTicks;
        private int ticks;

        private FadingMusicSound(SoundEvent event, int durationTicks, int fadeTicks) {
            super(event, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.durationTicks = Math.max(1, durationTicks);
            this.fadeTicks = Math.max(1, Math.min(fadeTicks, this.durationTicks / 2));
            this.relative = true;
            this.looping = false;
            this.delay = 0;
            this.volume = 0.0f;
            this.pitch = 1.0f;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public void tick() {
            ++this.ticks;
            if (!RctAwakeningClientState.active || this.ticks >= this.durationTicks) {
                this.stop();
                return;
            }
            float fadeIn = Mth.clamp((float)this.ticks / (float)this.fadeTicks, 0.0f, 1.0f);
            float fadeOut = Mth.clamp((float)(this.durationTicks - this.ticks) / (float)this.fadeTicks, 0.0f, 1.0f);
            this.volume = 1.0f * Math.min(fadeIn, fadeOut);
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }
}
