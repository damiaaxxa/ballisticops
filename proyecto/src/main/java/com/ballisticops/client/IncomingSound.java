package com.ballisticops.client;

import com.ballisticops.registry.ModSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * The roar of a missile coming down (sound A): starts ~5 s before impact, comes from the missile
 * itself, gets louder as it gets closer to you and shifts pitch with the Doppler effect.
 */
public class IncomingSound extends MovingSoundInstance {
    private static final double SPEED_OF_SOUND = 17.0;
    private final int id;
    private double lastDist = -1;
    private float doppler = 1.0f;
    private int gone;

    public IncomingSound(int id, Vec3d start) {
        super(ModSounds.INCOMING.value(), SoundCategory.BLOCKS, SoundInstance.createRandom());
        this.id = id;
        this.repeat = false;
        this.attenuationType = SoundInstance.AttenuationType.NONE;
        this.volume = 0.05f;
        this.x = start.x;
        this.y = start.y;
        this.z = start.z;
    }

    @Override
    public boolean shouldAlwaysPlay() {
        return true;
    }

    @Override
    public void tick() {
        Vec3d p = ClientMissileFx.position(id);
        if (p == null) {
            // Impact: the roar is cut by the blast (whose sound arrives a moment later).
            if (++gone > 3) setDone();
            this.volume *= 0.45f;
            return;
        }
        this.x = p.x;
        this.y = p.y;
        this.z = p.z;
        PlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        double d = Math.sqrt(player.squaredDistanceTo(p));
        if (lastDist >= 0) {
            double vr = d - lastDist;
            float target = (float) MathHelper.clamp(SPEED_OF_SOUND / (SPEED_OF_SOUND + vr), 0.7, 1.4);
            doppler += (target - doppler) * 0.3f;
        }
        lastDist = d;
        this.volume = (float) MathHelper.clamp(Math.pow(MathHelper.clamp(1.0 - d / 700.0, 0.0, 1.0), 1.3), 0.04, 1.0);
        this.pitch = doppler;
    }
}
