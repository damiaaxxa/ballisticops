package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** 0.6, server -> client: a plane too far away to be a real entity on this client (so it can still be seen and heard). */
public record PlaneTrackPayload(int id, int type, double x, double y, double z, float vx, float vy, float vz,
                                float qx, float qy, float qz, float qw, float throttle, float speed, int flags, float health,
                                boolean removed) implements CustomPayload {
    public static final CustomPayload.Id<PlaneTrackPayload> ID = new CustomPayload.Id<>(BallisticOps.id("plane_track"));
    public static final PacketCodec<RegistryByteBuf, PlaneTrackPayload> CODEC = PacketCodec.of(PlaneTrackPayload::write, PlaneTrackPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(id);
        buf.writeVarInt(type);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeFloat(vx);
        buf.writeFloat(vy);
        buf.writeFloat(vz);
        buf.writeFloat(qx);
        buf.writeFloat(qy);
        buf.writeFloat(qz);
        buf.writeFloat(qw);
        buf.writeFloat(throttle);
        buf.writeFloat(speed);
        buf.writeVarInt(flags);
        buf.writeFloat(health);
        buf.writeBoolean(removed);
    }

    private static PlaneTrackPayload read(RegistryByteBuf buf) {
        return new PlaneTrackPayload(buf.readVarInt(), buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readFloat(), buf.readBoolean());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
