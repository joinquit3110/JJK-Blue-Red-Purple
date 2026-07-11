package net.mcreator.jujutsucraft.addon.tenshadows.net;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

public record TenShadowsSyncPacket(int[] cooldowns, boolean offensive, int aimMode, String label) {
    public static void encode(TenShadowsSyncPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.cooldowns.length);
        for (int cooldown : packet.cooldowns) {
            buffer.writeVarInt(Math.max(0, cooldown));
        }
        buffer.writeBoolean(packet.offensive);
        buffer.writeVarInt(packet.aimMode);
        buffer.writeUtf(packet.label == null ? "" : packet.label, 64);
    }

    public static TenShadowsSyncPacket decode(FriendlyByteBuf buffer) {
        int encodedLength = Math.max(0, buffer.readVarInt());
        int[] cooldowns = new int[Math.min(64, encodedLength)];
        for (int i = 0; i < encodedLength; i++) {
            int value = buffer.readVarInt();
            if (i < cooldowns.length) {
                cooldowns[i] = value;
            }
        }
        return new TenShadowsSyncPacket(cooldowns, buffer.readBoolean(), buffer.readVarInt(), buffer.readUtf(64));
    }

    public static void handle(TenShadowsSyncPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> TenShadowsClientState.accept(packet)));
        context.setPacketHandled(true);
    }
}
