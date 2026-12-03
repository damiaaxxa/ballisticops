package com.ballisticops.network;

import com.ballisticops.BallisticOps;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client (0.5 patch): an explosion happened here; the client grows its smoke cloud / mushroom itself. */
public record ExplosionCloudPayload(double x, double y, double z, int tier, long seed) implements CustomPayload {
    public static final CustomPayload.Id<ExplosionCloudPayload> ID = new CustomPayload.Id<>(BallisticOps.id("explosion_cloud"));
    public static final PacketCodec<RegistryByteBuf, ExplosionCloudPayload> CODEC = PacketCodec.of(ExplosionCloudPayload::write, ExplosionCloudPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeVarInt(tier);
        buf.writeLong(seed);
    }

    private static ExplosionCloudPayload read(RegistryByteBuf buf) {
        return new ExplosionCloudPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt(), buf.readLong());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
