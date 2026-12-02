package com.ballisticops.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import net.minecraft.particle.ParticleEffect;

/** Spawns particles on this client only (used for missile trails, which are simulated client side). */
public final class ClientFx {
    private ClientFx() {
    }

    /** One particle with an exact velocity. Always spawned, whatever the distance to the camera. */
    public static void spawn(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz) {
        MinecraftClient c = MinecraftClient.getInstance();
        ClientPlayNetworkHandler nh = c.getNetworkHandler();
        if (nh == null || c.world == null) return;
        nh.onParticle(new ParticleS2CPacket(effect, true, false, x, y, z, (float) vx, (float) vy, (float) vz, 1.0f, 0));
    }

    /** A cloud of count particles around a point (spread dx/dy/dz, random speed). */
    public static void burst(ParticleEffect effect, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        MinecraftClient c = MinecraftClient.getInstance();
        ClientPlayNetworkHandler nh = c.getNetworkHandler();
        if (nh == null || c.world == null) return;
        nh.onParticle(new ParticleS2CPacket(effect, true, false, x, y, z, (float) dx, (float) dy, (float) dz, (float) speed, count));
    }
}
