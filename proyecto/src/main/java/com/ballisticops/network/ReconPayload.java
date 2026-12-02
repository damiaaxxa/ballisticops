package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

/**
 * Server -> client: satellite images (before / after) of the last strike from one launch pad.
 * Pixels are RGB packed in 3 bytes, row by row; size x size pixels each, blocksPerPixel blocks per pixel.
 */
public record ReconPayload(BlockPos pad, boolean available, BlockPos center, int size, int blocksPerPixel, String label,
                           long worldTime, byte[] before, byte[] after) implements CustomPayload {
    public static final CustomPayload.Id<ReconPayload> ID = new CustomPayload.Id<>(BallisticOps.id("recon"));
    public static final PacketCodec<RegistryByteBuf, ReconPayload> CODEC = PacketCodec.of(ReconPayload::write, ReconPayload::read);

    public static ReconPayload none(BlockPos pad) {
        return new ReconPayload(pad, false, BlockPos.ORIGIN, 0, 1, "", 0L, new byte[0], new byte[0]);
    }

    private void write(RegistryByteBuf buf) {
        buf.writeBlockPos(pad);
        buf.writeBoolean(available);
        buf.writeBlockPos(center);
        buf.writeVarInt(size);
        buf.writeVarInt(blocksPerPixel);
        buf.writeString(label);
        buf.writeLong(worldTime);
        buf.writeByteArray(before);
        buf.writeByteArray(after);
    }

    private static ReconPayload read(RegistryByteBuf buf) {
        return new ReconPayload(buf.readBlockPos(), buf.readBoolean(), buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(),
                buf.readString(), buf.readLong(), buf.readByteArray(), buf.readByteArray());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
