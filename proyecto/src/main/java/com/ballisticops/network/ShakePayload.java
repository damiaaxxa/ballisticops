package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client: shake the camera. */
public record ShakePayload(float intensity, int duration) implements CustomPayload {
    public static final CustomPayload.Id<ShakePayload> ID = new CustomPayload.Id<>(BallisticOps.id("shake"));
    public static final PacketCodec<RegistryByteBuf, ShakePayload> CODEC = PacketCodec.of(ShakePayload::write, ShakePayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeFloat(intensity);
        buf.writeVarInt(duration);
    }

    private static ShakePayload read(RegistryByteBuf buf) {
        return new ShakePayload(buf.readFloat(), buf.readVarInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
