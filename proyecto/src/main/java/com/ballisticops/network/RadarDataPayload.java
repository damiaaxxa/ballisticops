package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/** Server -> client: radar console data. Blips are absolute world positions. */
public record RadarDataPayload(BlockPos pos, boolean open, int tier, int range, boolean enabled, boolean voiceOn, int voice,
                               boolean alert, int sirens, int defenses, List<RadarBlip> blips, boolean jammed,
                               boolean sirenOn, boolean ignoreOwn, boolean nearOnly) implements CustomPayload {
    public static final CustomPayload.Id<RadarDataPayload> ID = new CustomPayload.Id<>(BallisticOps.id("radar_data"));
    public static final PacketCodec<RegistryByteBuf, RadarDataPayload> CODEC = PacketCodec.of(RadarDataPayload::write, RadarDataPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeBoolean(open);
        buf.writeVarInt(tier);
        buf.writeVarInt(range);
        buf.writeBoolean(enabled);
        buf.writeBoolean(voiceOn);
        buf.writeVarInt(voice);
        buf.writeBoolean(alert);
        buf.writeVarInt(sirens);
        buf.writeVarInt(defenses);
        RadarBlip.writeList(buf, blips);
        buf.writeBoolean(jammed);
        buf.writeBoolean(sirenOn);
        buf.writeBoolean(ignoreOwn);
        buf.writeBoolean(nearOnly);
    }

    private static RadarDataPayload read(RegistryByteBuf buf) {
        return new RadarDataPayload(buf.readBlockPos(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
                buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), RadarBlip.readList(buf),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
