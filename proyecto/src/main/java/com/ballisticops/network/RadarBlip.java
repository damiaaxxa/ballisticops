package com.ballisticops.network;

import net.minecraft.network.PacketByteBuf;

import java.util.ArrayList;
import java.util.List;

/** 0.6: one contact on a radar scope: where it is, where it is going and what kind of contact it is. */
public record RadarBlip(int id, double x, double y, double z, float vx, float vz, int kind) {
    /** Missile coming down on the base (alarm, sirens, countdown). */
    public static final int THREAT = 0;
    /** Low flyer (cruise / supersonic): seen late, no alarm. */
    public static final int SILENT = 1;
    /** One of ours (ignored by the radar). */
    public static final int OWN = 2;
    /** Launch seen by the early warning of a MK IV / MK V, still out of range. */
    public static final int LAUNCH = 3;
    /** Seen, but not heading for the base. */
    public static final int OTHER = 4;

    public void write(PacketByteBuf buf) {
        buf.writeVarInt(id);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeFloat(vx);
        buf.writeFloat(vz);
        buf.writeByte(kind);
    }

    public static RadarBlip read(PacketByteBuf buf) {
        return new RadarBlip(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(),
                buf.readByte());
    }

    public static void writeList(PacketByteBuf buf, List<RadarBlip> list) {
        buf.writeVarInt(list.size());
        for (RadarBlip b : list) b.write(buf);
    }

    public static List<RadarBlip> readList(PacketByteBuf buf) {
        int n = Math.min(256, buf.readVarInt());
        List<RadarBlip> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(read(buf));
        return out;
    }

    /** Colour on the scopes. */
    public int color(boolean blink) {
        return switch (kind) {
            case THREAT -> blink ? 0xFFFF4040 : 0xFFFFA0A0;
            case SILENT -> blink ? 0xFFFFB030 : 0xFFFFD890;
            case OWN -> 0xFF39C0FF;
            case LAUNCH -> blink ? 0xFFFF50FF : 0xFFFFB0FF;
            default -> 0xFFE07050;
        };
    }
}
