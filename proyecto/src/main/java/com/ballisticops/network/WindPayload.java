package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client: current wind (blocks per tick) for drifting smoke. */
public record WindPayload(float x, float z) implements CustomPayload {
    public static final CustomPayload.Id<WindPayload> ID = new CustomPayload.Id<>(BallisticOps.id("wind"));
    public static final PacketCodec<RegistryByteBuf, WindPayload> CODEC = PacketCodec.of(WindPayload::write, WindPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeFloat(x);
        buf.writeFloat(z);
    }

    private static WindPayload read(RegistryByteBuf buf) {
        return new WindPayload(buf.readFloat(), buf.readFloat());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
