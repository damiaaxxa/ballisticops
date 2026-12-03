package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

/** Client -> server: a button pressed on the radar console. */
public record RadarActionPayload(BlockPos pos, int action) implements CustomPayload {
    public static final int REFRESH = 0;
    public static final int TOGGLE_POWER = 1;
    public static final int TOGGLE_VOICE = 2;
    public static final int NEXT_VOICE = 3;
    public static final int TEST_VOICE = 4;
    public static final int TOGGLE_SIREN = 5;
    public static final int TOGGLE_OWN = 6;
    public static final int TOGGLE_NEAR = 7;

    public static final CustomPayload.Id<RadarActionPayload> ID = new CustomPayload.Id<>(BallisticOps.id("radar_action"));
    public static final PacketCodec<RegistryByteBuf, RadarActionPayload> CODEC = PacketCodec.of(RadarActionPayload::write, RadarActionPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(action);
    }

    private static RadarActionPayload read(RegistryByteBuf buf) {
        return new RadarActionPayload(buf.readBlockPos(), buf.readVarInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
