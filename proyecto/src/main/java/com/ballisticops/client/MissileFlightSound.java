package com.ballisticops.client;

import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.MathHelper;

/**
 * One looping layer of a flying missile's sound (0.4).
 * The sound is not tied to the entity: it follows the missile through {@link ClientMissileFx.Track},
 * which also works when the missile is far beyond render distance, so it never cuts off when the
 * missile flies past. Position, Doppler pitch and loudness are worked out by ClientMissileFx every tick:
 * - the position is where the missile WAS when the sound you hear now left it (speed of sound delay),
 * - two layers: the close crackling roar and the deep far-away rumble, cross-faded by distance,
 * - louder behind the missile (exhaust side) than in front of it,
 * - a supersonic missile is silent until its shock cone reaches you.
 */
public class MissileFlightSound extends MovingSoundInstance {
    private final ClientMissileFx.Track track;
    private final boolean farLayer;
    private final float basePitch;
    private int fadeOut;

    public MissileFlightSound(SoundEvent sound, ClientMissileFx.Track track, boolean farLayer, float basePitch) {
        super(sound, SoundCategory.BLOCKS, SoundInstance.createRandom());
        this.track = track;
        this.farLayer = farLayer;
        this.basePitch = basePitch;
        this.repeat = true;
        this.repeatDelay = 0;
        this.attenuationType = SoundInstance.AttenuationType.NONE;
        this.volume = 0.01f;
        this.pitch = basePitch;
        this.x = track.soundPos.x;
        this.y = track.soundPos.y;
        this.z = track.soundPos.z;
    }

    @Override
    public boolean shouldAlwaysPlay() {
        return true;
    }

    @Override
    public void tick() {
        if (track.gone) {
            // Impact or out of range: let the last bit of sound die away instead of cutting it.
            this.volume *= 0.72f;
            if (++fadeOut > 12 || this.volume < 0.005f) this.setDone();
            return;
        }
        this.x = track.soundPos.x;
        this.y = track.soundPos.y;
        this.z = track.soundPos.z;
        this.pitch = MathHelper.clamp(basePitch * track.doppler, 0.5f, 2.0f);
        this.volume = MathHelper.clamp(farLayer ? track.volFar : track.volNear, 0.0f, 1.0f);
    }
}
