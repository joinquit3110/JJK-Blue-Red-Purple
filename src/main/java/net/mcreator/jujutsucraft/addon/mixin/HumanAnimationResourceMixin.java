package net.mcreator.jujutsucraft.addon.mixin;

import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = {
        "net.mcreator.jujutsucraft.entity.model.ChosoModel",
        "net.mcreator.jujutsucraft.entity.model.CharlesBernardModel",
        "net.mcreator.jujutsucraft.entity.model.BayerModel",
        "net.mcreator.jujutsucraft.entity.model.CursedSpiritGrade01Model",
        "net.mcreator.jujutsucraft.entity.model.AwasakaJiroModel",
        "net.mcreator.jujutsucraft.entity.model.CurseUser1Model",
        "net.mcreator.jujutsucraft.entity.model.DaidoHaganeModel",
        "net.mcreator.jujutsucraft.entity.model.CurseUserModel",
        "net.mcreator.jujutsucraft.entity.model.EntityProjectionSorceryModel",
        "net.mcreator.jujutsucraft.entity.model.EsoModel",
        "net.mcreator.jujutsucraft.entity.model.FushiguroMegumiShibuyaModel",
        "net.mcreator.jujutsucraft.entity.model.FushiguroMegumiModel",
        "net.mcreator.jujutsucraft.entity.model.FushiguroTojiModel",
        "net.mcreator.jujutsucraft.entity.model.FushiguroTojiBugModel",
        "net.mcreator.jujutsucraft.entity.model.GetoSuguruModel",
        "net.mcreator.jujutsucraft.entity.model.GetoSuguruCurseUserModel",
        "net.mcreator.jujutsucraft.entity.model.GojoSatoruSchoolDaysModel",
        "net.mcreator.jujutsucraft.entity.model.GojoSatoruModel",
        "net.mcreator.jujutsucraft.entity.model.HakariKinjiModel",
        "net.mcreator.jujutsucraft.entity.model.HanamiModel",
        "net.mcreator.jujutsucraft.entity.model.HabaModel",
        "net.mcreator.jujutsucraft.entity.model.HazenokiModel",
        "net.mcreator.jujutsucraft.entity.model.HigurumaHiromiModel",
        "net.mcreator.jujutsucraft.entity.model.HoshiKiraraModel",
        "net.mcreator.jujutsucraft.entity.model.HanyuModel",
        "net.mcreator.jujutsucraft.entity.model.InoTakumaModel",
        "net.mcreator.jujutsucraft.entity.model.InumakiTogeModel",
        "net.mcreator.jujutsucraft.entity.model.IshigoriRyuModel",
        "net.mcreator.jujutsucraft.entity.model.ItadoriYujiModel",
        "net.mcreator.jujutsucraft.entity.model.ItadoriYujiShibuyaModel",
        "net.mcreator.jujutsucraft.entity.model.ItadoriYujiShinjukuModel",
        "net.mcreator.jujutsucraft.entity.model.JogoModel",
        "net.mcreator.jujutsucraft.entity.model.JujutsuSorcererModel",
        "net.mcreator.jujutsucraft.entity.model.KamoNoritoshiModel",
        "net.mcreator.jujutsucraft.entity.model.KenjakuModel",
        "net.mcreator.jujutsucraft.entity.model.KashimoHajimeModel",
        "net.mcreator.jujutsucraft.entity.model.KumiyaJuzoModel",
        "net.mcreator.jujutsucraft.entity.model.KurusuHanaModel",
        "net.mcreator.jujutsucraft.entity.model.KusakabeAtsuyaModel",
        "net.mcreator.jujutsucraft.entity.model.KukuruModel",
        "net.mcreator.jujutsucraft.entity.model.LarueModel",
        "net.mcreator.jujutsucraft.entity.model.MahitoModel",
        "net.mcreator.jujutsucraft.entity.model.MechamaruModel",
        "net.mcreator.jujutsucraft.entity.model.MeiMeiModel",
        "net.mcreator.jujutsucraft.entity.model.MiguelDancerModel",
        "net.mcreator.jujutsucraft.entity.model.MiguelModel",
        "net.mcreator.jujutsucraft.entity.model.MimikoModel",
        "net.mcreator.jujutsucraft.entity.model.MiyoRokujushiModel",
        "net.mcreator.jujutsucraft.entity.model.MiwaKasumiModel",
        "net.mcreator.jujutsucraft.entity.model.NanakoModel",
        "net.mcreator.jujutsucraft.entity.model.NanamiKentoModel",
        "net.mcreator.jujutsucraft.entity.model.NegiToshihisaModel",
        "net.mcreator.jujutsucraft.entity.model.NishimiyaMomoModel",
        "net.mcreator.jujutsucraft.entity.model.OkkotsuYutaModel",
        "net.mcreator.jujutsucraft.entity.model.NobaraKugisakiModel",
        "net.mcreator.jujutsucraft.entity.model.OkkotsuYutaCullingGameModel",
        "net.mcreator.jujutsucraft.entity.model.OrcasanModel",
        "net.mcreator.jujutsucraft.entity.model.PolymorphicSoulIsomerModel",
        "net.mcreator.jujutsucraft.entity.model.ReggieStarModel",
        "net.mcreator.jujutsucraft.entity.model.QModel",
        "net.mcreator.jujutsucraft.entity.model.RozetsuShikigamiModel",
        "net.mcreator.jujutsucraft.entity.model.ShigemoHarutaModel",
        "net.mcreator.jujutsucraft.entity.model.SudaManamiModel",
        "net.mcreator.jujutsucraft.entity.model.SukunaFushiguroModel",
        "net.mcreator.jujutsucraft.entity.model.SukunaModel",
        "net.mcreator.jujutsucraft.entity.model.TakabaFumihikoModel",
        "net.mcreator.jujutsucraft.entity.model.SukunaPerfectModel",
        "net.mcreator.jujutsucraft.entity.model.TodoAoiModel",
        "net.mcreator.jujutsucraft.entity.model.TransfiguredHumanModel",
        "net.mcreator.jujutsucraft.entity.model.UraumeModel",
        "net.mcreator.jujutsucraft.entity.model.TsukumoYukiModel",
        "net.mcreator.jujutsucraft.entity.model.YagaMasamichiModel",
        "net.mcreator.jujutsucraft.entity.model.YoshinoJunpeiModel",
        "net.mcreator.jujutsucraft.entity.model.YorozuModel",
        "net.mcreator.jujutsucraft.entity.model.ZeninNaobitoModel",
        "net.mcreator.jujutsucraft.entity.model.ZeninRantaModel",
        "net.mcreator.jujutsucraft.entity.model.ZeninNaoyaModel",
        "net.mcreator.jujutsucraft.entity.model.ZeninMakiModel",
        "net.mcreator.jujutsucraft.entity.model.ZeninMakiCullingGameModel",
        "net.mcreator.jujutsucraft.entity.model.ZeninJinichiModel",
        "net.mcreator.jujutsucraft.entity.model.ZeninOgiModel",
        "net.mcreator.jujutsucraft.entity.model.ZeninNaoyaCursedSpiritModel",
        "net.mcreator.jujutsucraft.entity.model.ZeninNobuakiModel"
}, remap = false)
public abstract class HumanAnimationResourceMixin {
    private static final ResourceLocation JJKBRP_HUMAN_ANIMATION =
            new ResourceLocation("jjkblueredpurple", "animations/human.animation.json");

    @Inject(method = "getAnimationResource", at = @At("HEAD"), cancellable = true, remap = false)
    private void jjkbrpUseAddonHumanAnimation(CallbackInfoReturnable<ResourceLocation> cir) {
        cir.setReturnValue(JJKBRP_HUMAN_ANIMATION);
    }
}
