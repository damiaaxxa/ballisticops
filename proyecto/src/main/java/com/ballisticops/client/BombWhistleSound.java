package com.ballisticops.client;

import com.ballisticops.missile.BombEntity;
import com.ballisticops.registry.ModSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.MathHelper;

/** The falling-bomb whistle (0.5): starts high and slides down while the bomb falls; louder the closer it is. */
public class BombWhistleSound extends MovingSoundInstance {
    private final BombEntity bomb;
    private final float base;
    private int ticks;
    private int fade;

    public BombWhistleSound(BombEntity bomb) {
        super(ModSounds.BOMB_WHISTLE.value(), SoundCategory.NEUTRAL, SoundInstance.createRandom());
        this.bomb = bomb;
        this.base = bomb.bomb().whistlePitch() * (0.95f + bomb.getRandom().nextFloat() * 0.1f);
        this.repeat = true;
        this.repeatDelay = 0;
        this.attenuationType = SoundInstance.AttenuationType.NONE;
        this.volume = 0.01f;
        this.pitch = base * 1.45f;
        this.x = bomb.getX();
        this.y = bomb.getY();
        this.z = bomb.getZ();
    }

    @Override
    public boolean shouldAlwaysPlay() {
        return true;
    }

    @Override
    public void tick() {
        Entity cam = MinecraftClient.getInstance().getCameraEntity();
        if (bomb.isRemoved() || cam == null || bomb.chuteOpen()) {
            this.volume *= 0.6f;
            if (++fade > 6 || this.volume < 0.004f) this.setDone();
            return;
        }
        ticks++;
        this.x = bomb.getX();
        this.y = bomb.getY();
        this.z = bomb.getZ();
        double d = cam.getEyePos().distanceTo(bomb.getEntityPos());
        float near = (float) MathHelper.clamp(1.0 - d / 170.0, 0.0, 1.0);
        float rise = MathHelper.clamp(ticks / 30.0f, 0.0f, 1.0f);
        this.volume = MathHelper.clamp(near * near * rise * 1.1f, 0.0f, 1.0f);
        float slide = MathHelper.clamp(ticks / 130.0f, 0.0f, 1.0f);
        this.pitch = MathHelper.clamp(base * (1.45f - 0.7f * slide), 0.5f, 2.0f);
    }
}
