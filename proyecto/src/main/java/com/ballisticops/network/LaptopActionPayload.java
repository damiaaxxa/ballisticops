package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/** Client -> server: something pressed on the laptop. "pad" is the launch pad OR radar the action applies to. */
public record LaptopActionPayload(BlockPos laptop, int action, BlockPos pad, int x, int y, int z, String text,
                                  List<BlockPos> route) implements CustomPayload {
    public static final int REFRESH = 0;
    public static final int SET_TARGET = 1;
    public static final int LAUNCH = 2;
    public static final int ABORT = 3;
    public static final int UNLINK = 4;
    public static final int SAVE_DRAFT = 5;
    public static final int SET_ROUTE = 6;
    public static final int RADAR_TOGGLE = 7;
    public static final int RADARS_ALL_OFF = 8;
    public static final int RADARS_ALL_ON = 9;
    public static final int UNLINK_RADAR = 10;
    public static final int CLEAR_HISTORY = 11;
    /** Launch every ready pad at once. x = delay in seconds. */
    public static final int SALVO = 12;
    /** Ask for the satellite images of the pad's last strike. */
    public static final int RECON = 13;
    /** 0.5: attack order for a cruise missile circling over its target. */
    public static final int STRIKE = 14;

    public static final CustomPayload.Id<LaptopActionPayload> ID = new CustomPayload.Id<>(BallisticOps.id("laptop_action"));
    public static final PacketCodec<RegistryByteBuf, LaptopActionPayload> CODEC = PacketCodec.of(LaptopActionPayload::write, LaptopActionPayload::read);

    public static LaptopActionPayload simple(BlockPos laptop, int action, BlockPos pad) {
        return new LaptopActionPayload(laptop, action, pad, 0, 0, 0, "", List.of());
    }

    private void write(RegistryByteBuf buf) {
        buf.writeBlockPos(laptop);
        buf.writeVarInt(action);
        buf.writeBlockPos(pad);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeString(text);
        NetUtil.writePositions(buf, route);
    }

    private static LaptopActionPayload read(RegistryByteBuf buf) {
        return new LaptopActionPayload(buf.readBlockPos(), buf.readVarInt(), buf.readBlockPos(), buf.readInt(), buf.readInt(),
                buf.readInt(), buf.readString(), NetUtil.readPositions(buf));
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
