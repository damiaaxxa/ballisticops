package com.ballisticops.network;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

final class NetUtil {
    private NetUtil() {
    }

    static void writePositions(PacketByteBuf buf, List<BlockPos> list) {
        buf.writeVarInt(list.size());
        for (BlockPos p : list) buf.writeBlockPos(p);
    }

    static List<BlockPos> readPositions(PacketByteBuf buf) {
        int n = Math.min(256, buf.readVarInt());
        List<BlockPos> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(buf.readBlockPos());
        return list;
    }

    static void writeVecs(PacketByteBuf buf, List<Vec3d> list) {
        buf.writeVarInt(list.size());
        for (Vec3d v : list) {
            buf.writeDouble(v.x);
            buf.writeDouble(v.y);
            buf.writeDouble(v.z);
        }
    }

    static List<Vec3d> readVecs(PacketByteBuf buf) {
        int n = Math.min(512, buf.readVarInt());
        List<Vec3d> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()));
        return list;
    }

    static void writeStrings(PacketByteBuf buf, List<String> list) {
        buf.writeVarInt(list.size());
        for (String s : list) buf.writeString(s);
    }

    static List<String> readStrings(PacketByteBuf buf) {
        int n = Math.min(256, buf.readVarInt());
        List<String> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(buf.readString());
        return list;
    }
}
