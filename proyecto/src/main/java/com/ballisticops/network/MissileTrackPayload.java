package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client: where a far-away missile is right now (for long-range trails and telemetry). */
public record MissileTrackPayload(int id, double x, double y, double z, float vx, float vy, float vz, int tier, int flags,
                                  int eta, int segStart, boolean removed) implements CustomPayload {
    public static final CustomPayload.Id<MissileTrackPayload> ID = new CustomPayload.Id<>(BallisticOps.id("missile_track"));
    public static final PacketCodec<RegistryByteBuf, MissileTrackPayload> CODEC = PacketCodec.of(MissileTrackPayload::write, MissileTrackPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(id);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeFloat(vx);
        buf.writeFloat(vy);
        buf.writeFloat(vz);
        buf.writeVarInt(tier);
        buf.writeVarInt(flags);
        buf.writeVarInt(eta + 1);
        buf.writeVarInt(segStart);
        buf.writeBoolean(removed);
    }

    private static MissileTrackPayload read(RegistryByteBuf buf) {
        return new MissileTrackPayload(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1,
                buf.readVarInt(), buf.readBoolean());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
