package com.ballisticops.network;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.BlockPos;

/** Snapshot of one radar, sent to the laptop screen. exists=false means the radar block is gone. */
public record RadarInfo(BlockPos pos, boolean exists, int tier, int range, boolean enabled, boolean alert, int contacts,
                        boolean jammed) {
    public void write(PacketByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeBoolean(exists);
        buf.writeVarInt(tier);
        buf.writeVarInt(range);
        buf.writeBoolean(enabled);
        buf.writeBoolean(alert);
        buf.writeVarInt(contacts);
        buf.writeBoolean(jammed);
    }

    public static RadarInfo read(PacketByteBuf buf) {
        return new RadarInfo(buf.readBlockPos(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
                buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readBoolean());
    }
}
