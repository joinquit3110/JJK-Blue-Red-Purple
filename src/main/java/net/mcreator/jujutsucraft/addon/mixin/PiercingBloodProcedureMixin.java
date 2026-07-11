package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.piercingblood.PiercingBloodController;
import net.mcreator.jujutsucraft.procedures.PiercingBloodProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Routing mixin for {@code PiercingBloodProcedure.execute()} that hands the reworked Piercing Blood
 * skill over to {@link PiercingBloodController} when the rework toggle is enabled, and otherwise
 * lets the original base procedure run unchanged.
 *
 * <p>The base {@code PiercingBloodProcedure.execute} is invoked every tick while the skill is held
 * by any caster (Choso, Itadori, Sukuna, NPCs, players). This mixin injects at the HEAD and decides,
 * per tick, whether to cancel and defer to the addon controller:</p>
 * <ol>
 *   <li>If the world is client-side or the entity is null, it returns immediately without cancelling
 *       (the reworked logic is server-side only, mirroring the base guard).</li>
 *   <li>If the {@code Rework_Toggle} game rule is disabled, it returns <em>without</em> cancelling so
 *       the original procedure body runs unchanged (Requirement 2.2).</li>
 *   <li>Otherwise it routes execution to {@link PiercingBloodController#tick} and cancels the base
 *       body so the original behavior never runs (Requirements 1.1, 2.3).</li>
 * </ol>
 *
 * <p>Because the toggle is read on every tick at the HEAD, a runtime change takes effect on the next
 * activation with no world reload (Requirement 2.4). The mixin itself is always installed and listed
 * in {@code mixins.jjkblueredpurple.json}; only its behavior is gated by the toggle (Requirement 1.4).</p>
 */
// Binds this addon mixin to the original target class so only the selected procedure behavior is altered.
@Mixin(value = {PiercingBloodProcedure.class}, remap = false)
public class PiercingBloodProcedureMixin {

    /**
     * Injects at the start of the base Piercing Blood procedure to route execution to the reworked
     * controller when the rework toggle is enabled, cancelling the original body in that case.
     *
     * @param world  world access used by the current mixin callback.
     * @param x      world coordinate value used by this callback.
     * @param y      world coordinate value used by this callback.
     * @param z      world coordinate value used by this callback.
     * @param entity entity involved in the current mixin operation.
     * @param ci     callback handle used to cancel or override the original procedure.
     */
    // Injects at method head so the addon can override the base behavior before the original procedure runs.
    @Inject(method = {"execute"}, at = {@At(value = "HEAD")}, cancellable = true, remap = false)
    private static void jjkbrp$routeToRework(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        // Reworked logic is server-side only; let the base client-side no-op path run.
        if (world.isClientSide() || entity == null) {
            return;
        }
        // Toggle disabled: return without cancelling so the original procedure body runs unchanged (Req 2.2).
        if (!AddonGameRules.enabled(entity, AddonGameRules.PIERCING_BLOOD_REWORK_ENABLED)) {
            return;
        }
        // Toggle enabled: route to the reworked controller and cancel the base body (Req 1.1, 2.3).
        PiercingBloodController.tick(world, x, y, z, entity);
        ci.cancel();
    }
}
