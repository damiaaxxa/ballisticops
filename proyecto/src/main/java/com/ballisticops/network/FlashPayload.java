package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client: white-out flash from a detonation. */
public record FlashPayload(float intensity, int hold, int fade) implements CustomPayload {
    public static final CustomPayload.Id<FlashPayload> ID = new CustomPayload.Id<>(BallisticOps.id("flash"));
    public static final PacketCodec<RegistryByteBuf, FlashPayload> CODEC = PacketCodec.of(FlashPayload::write, FlashPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeFloat(intensity);
        buf.writeVarInt(hold);
        buf.writeVarInt(fade);
    }

    private static FlashPayload read(RegistryByteBuf buf) {
        return new FlashPayload(buf.readFloat(), buf.readVarInt(), buf.readVarInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
