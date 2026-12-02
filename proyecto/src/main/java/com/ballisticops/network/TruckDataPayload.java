package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

/** Server -> client: state of a launcher truck for its control panel (open = open the panel). */
public record TruckDataPayload(int entityId, boolean open, int state, int tier, boolean hasTarget, BlockPos target, int x, int z)
        implements CustomPayload {
    public static final CustomPayload.Id<TruckDataPayload> ID = new CustomPayload.Id<>(BallisticOps.id("truck_data"));
    public static final PacketCodec<RegistryByteBuf, TruckDataPayload> CODEC = PacketCodec.of(TruckDataPayload::write, TruckDataPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeBoolean(open);
        buf.writeVarInt(state);
        buf.writeVarInt(tier + 1);
        buf.writeBoolean(hasTarget);
        buf.writeBlockPos(target);
        buf.writeInt(x);
        buf.writeInt(z);
    }

    private static TruckDataPayload read(RegistryByteBuf buf) {
        return new TruckDataPayload(buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt() - 1, buf.readBoolean(),
                buf.readBlockPos(), buf.readInt(), buf.readInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
