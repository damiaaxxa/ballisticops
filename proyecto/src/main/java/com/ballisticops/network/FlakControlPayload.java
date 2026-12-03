package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

/** 0.6, client -> server: the gunner of a flak gun holds the trigger, with this fuse distance (blocks). */
public record FlakControlPayload(BlockPos pos, boolean trigger, float fuse) implements CustomPayload {
    public static final CustomPayload.Id<FlakControlPayload> ID = new CustomPayload.Id<>(BallisticOps.id("flak_control"));
    public static final PacketCodec<RegistryByteBuf, FlakControlPayload> CODEC = PacketCodec.of(FlakControlPayload::write, FlakControlPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeBoolean(trigger);
        buf.writeFloat(fuse);
    }

    private static FlakControlPayload read(RegistryByteBuf buf) {
        return new FlakControlPayload(buf.readBlockPos(), buf.readBoolean(), buf.readFloat());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
