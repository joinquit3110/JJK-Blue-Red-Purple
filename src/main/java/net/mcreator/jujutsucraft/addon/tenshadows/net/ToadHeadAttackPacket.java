package net.mcreator.jujutsucraft.addon.tenshadows.net;

import java.util.UUID;
import java.util.function.Supplier;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/** Replays one head-only tongue attack without replacing the Toad's body movement animation. */
public record ToadHeadAttackPacket(UUID entityUuid, boolean barrage, long revision) {
    public static void encode(ToadHeadAttackPacket packet, FriendlyByteBuf buffer) {
        buffer.writeUUID(packet.entityUuid());
        buffer.writeBoolean(packet.barrage());
        buffer.writeVarLong(packet.revision());
    }

    public static ToadHeadAttackPacket decode(FriendlyByteBuf buffer) {
        return new ToadHeadAttackPacket(buffer.readUUID(), buffer.readBoolean(), buffer.readVarLong());
    }

    public static void handle(ToadHeadAttackPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ToadHeadAttackClientState.accept(
                        packet.entityUuid(), packet.barrage(), packet.revision())));
        context.setPacketHandled(true);
    }

    public static void send(ToadEntity toad, boolean barrage, int sequence) {
        if (toad == null || toad.level().isClientSide()) {
            return;
        }
        long revision = (toad.level().getGameTime() << 16) | (sequence & 0xFFFFL);
        ModNetworking.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> toad),
                new ToadHeadAttackPacket(toad.getUUID(), barrage, revision));
    }
}
