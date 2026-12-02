package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client: caught in an electromagnetic pulse (screen static for a while). */
public record EmpPayload(int ticks) implements CustomPayload {
    public static final CustomPayload.Id<EmpPayload> ID = new CustomPayload.Id<>(BallisticOps.id("emp"));
    public static final PacketCodec<RegistryByteBuf, EmpPayload> CODEC = PacketCodec.of(EmpPayload::write, EmpPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(ticks);
    }

    private static EmpPayload read(RegistryByteBuf buf) {
        return new EmpPayload(buf.readVarInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
