package com.ballisticops.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;

/**
 * Camera shake without mixins: every tick we remove last tick's offset from the player's
 * rotation and apply a new one. Minecraft interpolates rotation between ticks, so it looks smooth.
 */
public final class CameraShake {
    private static float strength;
    private static int remaining;
    private static int total;
    private static float appliedYaw;
    private static float appliedPitch;
    private static int clock;

    private CameraShake() {
    }

    public static void add(float intensity, int duration) {
        intensity *= BallisticOpsConfig.shake();
        if (intensity <= 0.0f) return;
        float current = total > 0 ? strength * remaining / (float) total : 0.0f;
        if (intensity >= current) {
            strength = Math.min(4.0f, intensity + current * 0.3f);
            remaining = duration;
            total = duration;
        } else {
            strength = Math.min(4.0f, current + intensity * 0.4f);
            remaining = Math.max(remaining, duration / 2);
            total = Math.max(total, remaining);
        }
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (p == null) {
            appliedYaw = 0;
            appliedPitch = 0;
            remaining = 0;
            return;
        }
        if (client.isPaused()) return;
        if (appliedYaw != 0 || appliedPitch != 0) {
            p.setYaw(p.getYaw() - appliedYaw);
            p.setPitch(p.getPitch() - appliedPitch);
            appliedYaw = 0;
            appliedPitch = 0;
        }
        if (remaining <= 0) return;
        float fade = remaining / (float) total;
        float s = strength * fade * fade;
        clock++;
        float yaw = s * (float) (Math.sin(clock * 1.7) * 0.65 + Math.sin(clock * 4.3 + 1.1) * 0.35) * 1.4f;
        float pitch = s * (float) (Math.sin(clock * 2.1 + 0.5) * 0.6 + Math.sin(clock * 5.3 + 2.0) * 0.4);
        float newPitch = MathHelper.clamp(p.getPitch() + pitch, -90.0f, 90.0f);
        appliedPitch = newPitch - p.getPitch();
        p.setPitch(newPitch);
        p.setYaw(p.getYaw() + yaw);
        appliedYaw = yaw;
        remaining--;
    }
}
