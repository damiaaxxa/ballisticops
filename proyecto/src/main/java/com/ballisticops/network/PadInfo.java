package com.ballisticops.network;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * Snapshot of one linked launch pad, sent to the laptop screen.
 * eta / impact / flight describe the missile currently in the air from this pad (eta = -1: none).
 */
public record PadInfo(BlockPos pos, int tier, boolean hasTarget, BlockPos target, int status, int countdown,
                      List<BlockPos> route, int missileId, int fuelPercent, int scheduled, int eta, BlockPos impact, int flight,
                      boolean recon) {
    public static final int OFFLINE = 0;
    public static final int EMPTY = 1;
    public static final int NO_TARGET = 2;
    public static final int READY = 3;
    public static final int COUNTDOWN = 4;
    public static final int LAUNCHED = 5;
    public static final int NO_FUEL = 6;
    public static final int FUELING = 7;
    public static final int SCHEDULED = 8;

    public void write(PacketByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(tier + 1);
        buf.writeBoolean(hasTarget);
        buf.writeBlockPos(target);
        buf.writeVarInt(status);
        buf.writeVarInt(countdown);
        NetUtil.writePositions(buf, route);
        buf.writeVarInt(missileId + 1);
        buf.writeVarInt(fuelPercent);
        buf.writeVarInt(scheduled);
        buf.writeVarInt(eta + 1);
        buf.writeBlockPos(impact);
        buf.writeVarInt(flight);
        buf.writeBoolean(recon);
    }

    public static PadInfo read(PacketByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int tier = buf.readVarInt() - 1;
        boolean hasTarget = buf.readBoolean();
        BlockPos target = buf.readBlockPos();
        int status = buf.readVarInt();
        int countdown = buf.readVarInt();
        List<BlockPos> route = NetUtil.readPositions(buf);
        int missileId = buf.readVarInt() - 1;
        int fuel = buf.readVarInt();
        int scheduled = buf.readVarInt();
        int eta = buf.readVarInt() - 1;
        BlockPos impact = buf.readBlockPos();
        int flight = buf.readVarInt();
        boolean recon = buf.readBoolean();
        return new PadInfo(pos, tier, hasTarget, target, status, countdown, route, missileId, fuel, scheduled, eta, impact, flight, recon);
    }
}
