package com.ballisticops.client;

import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.registry.ModSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.MathHelper;

/**
 * Looping engine roar that follows the missile and stays audible up to ~450 blocks.
 * Doppler: the pitch rises while it comes toward you and drops as it flies away.
 * Cruise missiles use a jet-engine whine instead of the rocket roar; a dead engine goes silent.
 */
public class MissileFlightSound extends MovingSoundInstance {
    private static final double SPEED_OF_SOUND = 17.0;
    private final MissileEntity missile;
    private final float basePitch;
    private double lastDist = -1;
    private float doppler = 1.0f;
    private float engine = 1.0f;

    public MissileFlightSound(MissileEntity missile) {
        super(missile.getTier() == MissileTier.CRUISE ? ModSounds.JET_LOOP.value() : ModSounds.ROCKET_LOOP.value(),
                SoundCategory.BLOCKS, SoundInstance.createRandom());
        this.missile = missile;
        this.repeat = true;
        this.repeatDelay = 0;
        this.attenuationType = SoundInstance.AttenuationType.NONE;
        MissileTier tier = missile.getTier();
        this.basePitch = tier == MissileTier.TITAN ? 0.75f : tier.big() ? 0.88f : 1.0f;
        this.pitch = basePitch;
        this.volume = 0.05f;
        this.x = missile.getX();
        this.y = missile.getY();
        this.z = missile.getZ();
    }

    @Override
    public boolean shouldAlwaysPlay() {
        return true;
    }

    @Override
    public void tick() {
        if (missile.isRemoved()) {
            this.setDone();
            return;
        }
        this.x = missile.getX();
        this.y = missile.getY();
        this.z = missile.getZ();
        PlayerEntity player = MinecraftClient.getInstance().player;
        double d = player == null ? 0 : Math.sqrt(player.squaredDistanceTo(x, y, z));
        if (lastDist >= 0) {
            double vr = d - lastDist;
            float target = (float) MathHelper.clamp(SPEED_OF_SOUND / (SPEED_OF_SOUND + vr), 0.65, 1.45);
            doppler += (target - doppler) * 0.25f;
        }
        lastDist = d;
        boolean on = (missile.flags() & MissileEntity.FLAG_ENGINE) != 0 && (missile.flags() & MissileEntity.FLAG_WATER) == 0;
        engine += ((on ? 1.0f : 0.0f) - engine) * 0.15f;
        this.volume = (float) Math.pow(MathHelper.clamp(1.0 - d / 450.0, 0.0, 1.0), 1.7) * engine;
        this.pitch = basePitch * doppler;
    }
}
