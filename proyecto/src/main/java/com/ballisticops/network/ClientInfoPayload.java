package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Client -> server on join: which optional client mods are installed (Sound Physics Remastered). */
public record ClientInfoPayload(boolean soundPhysics) implements CustomPayload {
    public static final CustomPayload.Id<ClientInfoPayload> ID = new CustomPayload.Id<>(BallisticOps.id("client_info"));
    public static final PacketCodec<RegistryByteBuf, ClientInfoPayload> CODEC = PacketCodec.of(ClientInfoPayload::write, ClientInfoPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeBoolean(soundPhysics);
    }

    private static ClientInfoPayload read(RegistryByteBuf buf) {
        return new ClientInfoPayload(buf.readBoolean());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
