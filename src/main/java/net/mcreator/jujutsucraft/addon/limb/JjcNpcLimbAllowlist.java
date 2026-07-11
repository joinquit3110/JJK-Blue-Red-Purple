package net.mcreator.jujutsucraft.addon.limb;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.mcreator.jujutsucraft.entity.DagonEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Hard runtime gate for JJC humanoid NPC limb loss.
 *
 * <p>Only entities listed here may receive NPC limb-loss state. Entries are human.geo humanoids or
 * vetted custom Gecko humanoids with stable limb bones. The editable audit list lives in
 * {@code JJC_NPC_LIMB_ALLOWLIST.md}; after changing that file, sync this set before building.</p>
 */
public final class JjcNpcLimbAllowlist {
    public static final String JJC_NAMESPACE = "jujutsucraft";

    private static final Set<String> ALLOWED_NPC_IDS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "jujutsucraft:awasaka_jiro",
            "jujutsucraft:bayer",
            "jujutsucraft:charles_bernard",
            "jujutsucraft:choso",
            "jujutsucraft:curse_user",
            "jujutsucraft:curse_user_1",
            "jujutsucraft:cursed_spirit_grade_01",
            "jujutsucraft:dagon",
            "jujutsucraft:daido_hagane",
            "jujutsucraft:dhruv_lakdawalla",
            "jujutsucraft:eso",
            "jujutsucraft:fushiguro_megumi",
            "jujutsucraft:fushiguro_megumi_shibuya",
            "jujutsucraft:fushiguro_toji",
            "jujutsucraft:fushiguro_toji_bug",
            "jujutsucraft:geto_suguru",
            "jujutsucraft:geto_suguru_curse_user",
            "jujutsucraft:gojo_satoru",
            "jujutsucraft:gojo_satoru_school_days",
            "jujutsucraft:haba",
            "jujutsucraft:hakari_kinji",
            "jujutsucraft:hanami",
            "jujutsucraft:hanyu",
            "jujutsucraft:hazenoki",
            "jujutsucraft:higuruma_hiromi",
            "jujutsucraft:hoshi_kirara",
            "jujutsucraft:ino_takuma",
            "jujutsucraft:inumaki_toge",
            "jujutsucraft:ishigori_ryu",
            "jujutsucraft:itadori_yuji",
            "jujutsucraft:itadori_yuji_shibuya",
            "jujutsucraft:itadori_yuji_shinjuku",
            "jujutsucraft:jogo",
            "jujutsucraft:jujutsu_sorcerer",
            "jujutsucraft:kamo_noritoshi",
            "jujutsucraft:kashimo_hajime",
            "jujutsucraft:kenjaku",
            "jujutsucraft:kukuru",
            "jujutsucraft:kumiya_juzo",
            "jujutsucraft:kurusu_hana",
            "jujutsucraft:kusakabe_atsuya",
            "jujutsucraft:larue",
            "jujutsucraft:mahito",
            "jujutsucraft:mechamaru",
            "jujutsucraft:mei_mei",
            "jujutsucraft:miguel",
            "jujutsucraft:miguel_dancer",
            "jujutsucraft:mimiko",
            "jujutsucraft:miwa_kasumi",
            "jujutsucraft:miyo_rokujushi",
            "jujutsucraft:nanako",
            "jujutsucraft:nanami_kento",
            "jujutsucraft:negi_toshihisa",
            "jujutsucraft:nishimiya_momo",
            "jujutsucraft:nobara_kugisaki",
            "jujutsucraft:okkotsu_yuta",
            "jujutsucraft:okkotsu_yuta_culling_game",
            "jujutsucraft:orcasan",
            "jujutsucraft:panda_normal",
            "jujutsucraft:polymorphic_soul_isomer",
            "jujutsucraft:q",
            "jujutsucraft:reggie_star",
            "jujutsucraft:rozetsu",
            "jujutsucraft:rozetsu_shikigami",
            "jujutsucraft:shigemo_haruta",
            "jujutsucraft:suda_manami",
            "jujutsucraft:sukuna",
            "jujutsucraft:sukuna_fushiguro",
            "jujutsucraft:sukuna_perfect",
            "jujutsucraft:takaba_fumihiko",
            "jujutsucraft:todo_aoi",
            "jujutsucraft:transfigured_human",
            "jujutsucraft:tsukumo_yuki",
            "jujutsucraft:uro_takako",
            "jujutsucraft:uraume",
            "jujutsucraft:yaga_masamichi",
            "jujutsucraft:yorozu",
            "jujutsucraft:yoshino_junpei",
            "jujutsucraft:zenin_chojuro",
            "jujutsucraft:zenin_jinichi",
            "jujutsucraft:zenin_maki",
            "jujutsucraft:zenin_maki_culling_game",
            "jujutsucraft:zenin_naobito",
            "jujutsucraft:zenin_naoya",
            "jujutsucraft:zenin_naoya_cursed_spirit",
            "jujutsucraft:zenin_nobuaki",
            "jujutsucraft:zenin_ogi",
            "jujutsucraft:zenin_ranta"
    )));

    private static final Set<String> CURSE_LIKE_IDS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "jujutsucraft:cursed_spirit_grade_01",
            "jujutsucraft:dagon",
            "jujutsucraft:hanami",
            "jujutsucraft:jogo",
            "jujutsucraft:mahito",
            "jujutsucraft:polymorphic_soul_isomer",
            "jujutsucraft:rozetsu",
            "jujutsucraft:transfigured_human",
            "jujutsucraft:zenin_naoya_cursed_spirit"
    )));

    private JjcNpcLimbAllowlist() {
    }

    public static boolean canLoseLimbs(LivingEntity entity) {
        if (entity instanceof Player) {
            return true;
        }
        return isAllowedNpc(entity);
    }

    public static boolean isAllowedNpc(LivingEntity entity) {
        ResourceLocation id = getEntityTypeId(entity);
        if (id == null || !ALLOWED_NPC_IDS.contains(id.toString())) {
            return false;
        }
        if ("jujutsucraft:dagon".equals(id.toString())) {
            return isDagonHumanoidForm(entity);
        }
        return true;
    }

    public static boolean isDagonHumanoidForm(LivingEntity entity) {
        if (entity instanceof DagonEntity dagon) {
            return ((Integer)dagon.getEntityData().get(DagonEntity.DATA_form)).intValue() == 1;
        }
        return false;
    }

    public static boolean isJjcNpc(LivingEntity entity) {
        ResourceLocation id = getEntityTypeId(entity);
        return id != null && JJC_NAMESPACE.equals(id.getNamespace());
    }

    public static boolean isCurseLike(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        if (entity.getPersistentData().getBoolean("CursedSpirit")) {
            return true;
        }
        ResourceLocation id = getEntityTypeId(entity);
        if (id != null && isCurseLikeId(id.toString())) {
            return true;
        }
        String className = entity.getClass().getSimpleName().toLowerCase(Locale.ROOT);
        return className.contains("cursedspirit") || className.contains("jogo")
                || className.contains("hanami") || className.contains("mahito")
                || className.contains("dagon") || className.contains("transfigured")
                || className.contains("polymorphicsoulisomer")
                || className.contains("naoyacursedspirit");
    }

    public static boolean isCurseLikeId(String entityTypeId) {
        if (entityTypeId == null || entityTypeId.isBlank()) {
            return false;
        }
        String id = entityTypeId.toLowerCase(Locale.ROOT);
        return CURSE_LIKE_IDS.contains(id) || id.startsWith("jujutsucraft:cursed_spirit_grade_");
    }

    public static ResourceLocation getEntityTypeId(LivingEntity entity) {
        if (entity == null || entity.getType() == null) {
            return null;
        }
        return ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
    }
}
