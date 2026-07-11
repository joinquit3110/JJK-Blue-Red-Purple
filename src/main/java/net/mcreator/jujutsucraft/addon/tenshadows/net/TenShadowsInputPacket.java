package net.mcreator.jujutsucraft.addon.tenshadows.net;

import java.util.function.Supplier;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsData;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.NueRideController;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadRideController;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

public record TenShadowsInputPacket(boolean crouch, boolean crouchEdge, boolean jump, boolean sprint,
                                    float forward, float strafe, boolean attack, boolean attackEdge) {
    public static void encode(TenShadowsInputPacket packet, FriendlyByteBuf buffer) {
        buffer.writeBoolean(packet.crouch);
        buffer.writeBoolean(packet.crouchEdge);
        buffer.writeBoolean(packet.jump);
        buffer.writeBoolean(packet.sprint);
        buffer.writeFloat(packet.forward);
        buffer.writeFloat(packet.strafe);
        buffer.writeBoolean(packet.attack);
        buffer.writeBoolean(packet.attackEdge);
    }

    public static TenShadowsInputPacket decode(FriendlyByteBuf buffer) {
        return new TenShadowsInputPacket(buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                buffer.readBoolean(), buffer.readFloat(), buffer.readFloat(), buffer.readBoolean(),
                buffer.readBoolean());
    }

    public static void handle(TenShadowsInputPacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) {
                return;
            }
            var data = player.getPersistentData();
            long now = player.level().getGameTime();
            data.putLong(TenShadowsData.KEY_INPUT_TICK, now);
            data.putBoolean(TenShadowsData.KEY_INPUT_CROUCH, packet.crouch);
            data.putBoolean(TenShadowsData.KEY_INPUT_JUMP, packet.jump);
            data.putBoolean(TenShadowsData.KEY_INPUT_SPRINT, packet.sprint);
            data.putFloat(TenShadowsData.KEY_INPUT_FORWARD, packet.forward);
            data.putFloat(TenShadowsData.KEY_INPUT_STRAFE, packet.strafe);
            data.putBoolean(TenShadowsData.KEY_INPUT_ATTACK, packet.attack);
            if (packet.attackEdge) {
                data.putLong(TenShadowsData.KEY_INPUT_ATTACK_EDGE_TICK, now);
                data.putLong(TenShadowsData.KEY_INPUT_ATTACK_START_TICK, now);
            } else if (!packet.attack) {
                data.remove(TenShadowsData.KEY_INPUT_ATTACK_START_TICK);
            }
            if (packet.crouchEdge) {
                long previous = data.getLong("jjkbrp_ts_last_crouch_edge");
                data.putLong("jjkbrp_ts_last_crouch_edge", now);
                data.putLong(TenShadowsData.KEY_INPUT_CROUCH_EDGE_TICK, now);
                data.putBoolean("jjkbrp_ts_double_crouch", previous > 0L && now - previous <= 12L);
                ToadRideController.handleServerCrouchEdge(player);
                NueRideController.handleServerCrouchEdge(player);
            }
        });
        context.setPacketHandled(true);
    }
}
