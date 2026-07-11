package net.mcreator.jujutsucraft.addon.tenshadows.net;

import java.util.function.Supplier;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/** Synchronizes the ridden Toad's real takeoff/landing phase to every observing client. */
public record ToadHopAnimationPacket(int entityId, boolean airborne) {
    public static void encode(ToadHopAnimationPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.entityId());
        buffer.writeBoolean(packet.airborne());
    }

    public static ToadHopAnimationPacket decode(FriendlyByteBuf buffer) {
        return new ToadHopAnimationPacket(buffer.readVarInt(), buffer.readBoolean());
    }

    public static void handle(ToadHopAnimationPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ToadHopAnimationClientState.accept(packet.entityId(), packet.airborne())));
        context.setPacketHandled(true);
    }

    public static void send(ToadEntity toad, boolean airborne) {
        if (toad == null || toad.level().isClientSide()) {
            return;
        }
        ModNetworking.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> toad),
                new ToadHopAnimationPacket(toad.getId(), airborne));
    }
}
