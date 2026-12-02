package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client: a blast was close enough to muffle your hearing (0..1) for a while, with ringing. */
public record EarPayload(float strength, int ticks) implements CustomPayload {
    public static final CustomPayload.Id<EarPayload> ID = new CustomPayload.Id<>(BallisticOps.id("ears"));
    public static final PacketCodec<RegistryByteBuf, EarPayload> CODEC = PacketCodec.of(EarPayload::write, EarPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeFloat(strength);
        buf.writeVarInt(ticks);
    }

    private static EarPayload read(RegistryByteBuf buf) {
        return new EarPayload(buf.readFloat(), buf.readVarInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
