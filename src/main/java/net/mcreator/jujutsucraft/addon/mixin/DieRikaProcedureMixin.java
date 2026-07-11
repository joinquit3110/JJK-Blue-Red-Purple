package net.mcreator.jujutsucraft.addon.mixin;

import java.util.UUID;
import net.mcreator.jujutsucraft.addon.yuta.YutaCopyStore;
import net.mcreator.jujutsucraft.entity.Rika2Entity;
import net.mcreator.jujutsucraft.entity.RikaEntity;
import net.mcreator.jujutsucraft.procedures.DieRikaProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value={DieRikaProcedure.class}, remap=false)
public class DieRikaProcedureMixin {
    @Inject(method={"execute"}, at={@At(value="TAIL")}, remap=false)
    private static void jjkbrp$clearYutaCopiesOnlyForOwnedRikaDeath(LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level) || !(entity instanceof RikaEntity || entity instanceof Rika2Entity)) {
            return;
        }
        ServerPlayer owner = jjkbrp$resolveOwner(level, entity);
        if (owner != null) {
            YutaCopyStore.handleOwnedRikaCurseLifted(owner, entity);
        }
    }

    private static ServerPlayer jjkbrp$resolveOwner(ServerLevel level, Entity rika) {
        CompoundTag data = rika.getPersistentData();
        String ownerUuid = data.getString("OWNER_UUID");
        if (ownerUuid != null && !ownerUuid.isBlank()) {
            try {
                ServerPlayer owner = level.getServer().getPlayerList().getPlayer(UUID.fromString(ownerUuid));
                if (owner != null) {
                    return owner;
                }
            } catch (Exception ignored) {
            }
        }
        String rikaUuid = rika.getUUID().toString();
        double friend = data.getDouble("friend_num");
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            CompoundTag playerData = player.getPersistentData();
            if (rikaUuid.equals(playerData.getString("RIKA_UUID"))) {
                return player;
            }
            if (friend != 0.0D && Math.abs(friend - playerData.getDouble("friend_num")) <= 0.001D) {
                return player;
            }
        }
        return null;
    }
}
