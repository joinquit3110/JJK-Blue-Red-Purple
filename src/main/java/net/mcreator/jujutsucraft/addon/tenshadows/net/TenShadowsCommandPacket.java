package net.mcreator.jujutsucraft.addon.tenshadows.net;

import java.util.function.Supplier;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsWheel;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

public record TenShadowsCommandPacket(double entryId) {
    public static void encode(TenShadowsCommandPacket packet, FriendlyByteBuf buffer) {
        buffer.writeDouble(packet.entryId);
    }

    public static TenShadowsCommandPacket decode(FriendlyByteBuf buffer) {
        return new TenShadowsCommandPacket(buffer.readDouble());
    }

    public static void handle(TenShadowsCommandPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null && TenShadowsWheel.isEntry(packet.entryId)) {
                TenShadowsWheel.handle(player, packet.entryId);
            }
        });
        context.setPacketHandled(true);
    }
}
