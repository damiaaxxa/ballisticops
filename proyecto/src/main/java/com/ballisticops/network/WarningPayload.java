package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client: you are inside the predicted impact zone of a missile tracked by radar. */
public record WarningPayload(int eta, String label) implements CustomPayload {
    public static final CustomPayload.Id<WarningPayload> ID = new CustomPayload.Id<>(BallisticOps.id("warning"));
    public static final PacketCodec<RegistryByteBuf, WarningPayload> CODEC = PacketCodec.of(WarningPayload::write, WarningPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(Math.max(0, eta));
        buf.writeString(label);
    }

    private static WarningPayload read(RegistryByteBuf buf) {
        return new WarningPayload(buf.readVarInt(), buf.readString());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
