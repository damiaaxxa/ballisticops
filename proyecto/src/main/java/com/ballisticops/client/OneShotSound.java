package com.ballisticops.client;

import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;

/** A sound played once at a point, with its loudness set directly (no distance attenuation). */
public class OneShotSound extends MovingSoundInstance {
    public OneShotSound(SoundEvent sound, Vec3d at, float volume, float pitch) {
        super(sound, SoundCategory.BLOCKS, SoundInstance.createRandom());
        this.repeat = false;
        this.attenuationType = SoundInstance.AttenuationType.NONE;
        this.volume = Math.max(0.001f, Math.min(1.0f, volume));
        this.pitch = pitch;
        this.x = at.x;
        this.y = at.y;
        this.z = at.z;
    }

    @Override
    public boolean shouldAlwaysPlay() {
        return true;
    }

    @Override
    public void tick() {
    }
}
