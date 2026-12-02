package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Client -> server: a button of the launcher truck panel. 0 target, 1 deploy, 2 lower/abort, 3 launch, 4 unload. */
public record TruckActionPayload(int entityId, int action, int x, int z) implements CustomPayload {
    public static final int SET_TARGET = 0;
    public static final int DEPLOY = 1;
    public static final int LOWER = 2;
    public static final int LAUNCH = 3;
    public static final int UNLOAD = 4;
    public static final CustomPayload.Id<TruckActionPayload> ID = new CustomPayload.Id<>(BallisticOps.id("truck_action"));
    public static final PacketCodec<RegistryByteBuf, TruckActionPayload> CODEC = PacketCodec.of(TruckActionPayload::write, TruckActionPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeVarInt(action);
        buf.writeInt(x);
        buf.writeInt(z);
    }

    private static TruckActionPayload read(RegistryByteBuf buf) {
        return new TruckActionPayload(buf.readVarInt(), buf.readVarInt(), buf.readInt(), buf.readInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
