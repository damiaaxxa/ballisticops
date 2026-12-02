package com.ballisticops.client;

import com.ballisticops.registry.ModSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;

/**
 * Temporary hearing loss after a close blast: every game sound is muffled (much quieter) and an
 * ear-ringing tone plays, then hearing slowly comes back. No nausea, no blindness.
 */
public final class Deafen {
    private static float strength;
    private static int hold;
    private static int recover = 1;
    private static int age;
    private static boolean active;
    private static RingSound ring;

    private Deafen() {
    }

    public static void trigger(float s, int ticks) {
        if (s <= current()) return;
        strength = Math.min(1.0f, s);
        hold = (int) (ticks * 0.3f);
        recover = Math.max(1, ticks - hold);
        age = 0;
        active = true;
        MinecraftClient c = MinecraftClient.getInstance();
        if (ring == null || ring.isDone()) {
            ring = new RingSound();
            c.getSoundManager().play(ring);
        }
    }

    public static void tick(MinecraftClient c) {
        if (!active) return;
        age++;
        if (age > hold + recover) active = false;
    }

    /** 0 = normal hearing, 1 = almost deaf. */
    public static float current() {
        if (!active) return 0.0f;
        if (age < hold) return strength;
        float t = (age - hold) / (float) recover;
        return strength * (float) Math.pow(Math.max(0.0f, 1.0f - t), 1.5);
    }

    /** Volume multiplier for every other sound. */
    public static float factor() {
        return 1.0f - current() * 0.85f;
    }

    private static final class RingSound extends MovingSoundInstance {
        RingSound() {
            super(ModSounds.TINNITUS.value(), SoundCategory.MASTER, SoundInstance.createRandom());
            this.repeat = true;
            this.repeatDelay = 0;
            this.attenuationType = SoundInstance.AttenuationType.NONE;
            this.volume = 0.01f;
        }

        @Override
        public boolean shouldAlwaysPlay() {
            return true;
        }

        @Override
        public void tick() {
            float cur = current();
            if (cur <= 0.01f) {
                setDone();
                return;
            }
            MinecraftClient c = MinecraftClient.getInstance();
            if (c.player != null) {
                this.x = c.player.getX();
                this.y = c.player.getEyeY();
                this.z = c.player.getZ();
            }
            this.volume = Math.min(0.75f, 0.12f + cur * 0.6f);
        }
    }
}
