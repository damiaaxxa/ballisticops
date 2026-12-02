package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Server -> client: open (or refresh) the laptop screen. */
public record LaptopDataPayload(BlockPos laptop, boolean open, String message, List<PadInfo> pads, List<RadarInfo> radars,
                                List<Vec3d> blips, List<BlockPos> history, List<BlockPos> draftPads,
                                List<String> draftTexts) implements CustomPayload {
    public static final CustomPayload.Id<LaptopDataPayload> ID = new CustomPayload.Id<>(BallisticOps.id("laptop_data"));
    public static final PacketCodec<RegistryByteBuf, LaptopDataPayload> CODEC = PacketCodec.of(LaptopDataPayload::write, LaptopDataPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeBlockPos(laptop);
        buf.writeBoolean(open);
        buf.writeString(message);
        buf.writeVarInt(pads.size());
        for (PadInfo p : pads) p.write(buf);
        buf.writeVarInt(radars.size());
        for (RadarInfo r : radars) r.write(buf);
        NetUtil.writeVecs(buf, blips);
        NetUtil.writePositions(buf, history);
        NetUtil.writePositions(buf, draftPads);
        NetUtil.writeStrings(buf, draftTexts);
    }

    private static LaptopDataPayload read(RegistryByteBuf buf) {
        BlockPos laptop = buf.readBlockPos();
        boolean open = buf.readBoolean();
        String message = buf.readString();
        int n = buf.readVarInt();
        List<PadInfo> pads = new ArrayList<>(n);
        for (int i = 0; i < n; i++) pads.add(PadInfo.read(buf));
        int m = buf.readVarInt();
        List<RadarInfo> radars = new ArrayList<>(m);
        for (int i = 0; i < m; i++) radars.add(RadarInfo.read(buf));
        List<Vec3d> blips = NetUtil.readVecs(buf);
        List<BlockPos> history = NetUtil.readPositions(buf);
        List<BlockPos> draftPads = NetUtil.readPositions(buf);
        List<String> draftTexts = NetUtil.readStrings(buf);
        return new LaptopDataPayload(laptop, open, message, pads, radars, blips, history, draftPads, draftTexts);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
