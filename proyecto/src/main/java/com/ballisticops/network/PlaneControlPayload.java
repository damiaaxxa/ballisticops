package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/**
 * Client -> server, every tick while flying a bomber (0.5): the pilot's client moves the plane and reports
 * throttle, roll, speed and state flags (airborne, gear, brakes). crashSpeed > 0 means it just hit the ground.
 */
public record PlaneControlPayload(int entityId, float throttle, float roll, float speed, int flags, float crashSpeed,
                                  float qx, float qy, float qz, float qw) implements CustomPayload {
    public static final CustomPayload.Id<PlaneControlPayload> ID = new CustomPayload.Id<>(BallisticOps.id("plane_control"));
    public static final PacketCodec<RegistryByteBuf, PlaneControlPayload> CODEC = PacketCodec.of(PlaneControlPayload::write, PlaneControlPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeFloat(throttle);
        buf.writeFloat(roll);
        buf.writeFloat(speed);
        buf.writeVarInt(flags);
        buf.writeFloat(crashSpeed);
        buf.writeFloat(qx);
        buf.writeFloat(qy);
        buf.writeFloat(qz);
        buf.writeFloat(qw);
    }

    private static PlaneControlPayload read(RegistryByteBuf buf) {
        return new PlaneControlPayload(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
