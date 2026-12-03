package com.ballisticops.client;

import com.ballisticops.registry.ModSounds;
import com.ballisticops.vehicle.PlaneEntity;
import com.ballisticops.vehicle.PlaneType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Looping sounds of a bomber (0.5): the radial engines (with Doppler when it flies past), the dive siren,
 * and the wind in the cockpit for whoever is on board.
 */
public class PlaneSound extends MovingSoundInstance {
    public enum Kind { ENGINE, ENGINE_FAR, SIREN, WIND, GUNS, GUNS_FAR }

    /** Speed of sound in blocks per tick. */
    private static final double SOUND_SPEED = 17.0;

    private final PlaneEntity plane;
    private final Kind kind;
    /** Engines of multi-engine bombers are never perfectly in step: the slight detune makes the typical beating drone. */
    private final float detune;
    private float level;
    private int fade;

    public PlaneSound(PlaneEntity plane, Kind kind) {
        this(plane, kind, 1.0f);
    }

    public PlaneSound(PlaneEntity plane, Kind kind, float detune) {
        super(switch (kind) {
            case ENGINE -> ModSounds.PROP_ENGINE.value();
            case ENGINE_FAR -> ModSounds.PROP_ENGINE_FAR.value();
            case SIREN -> ModSounds.DIVE_SIREN.value();
            case WIND -> ModSounds.COCKPIT_WIND.value();
            case GUNS -> ModSounds.GUN_FIRE.value();
            case GUNS_FAR -> ModSounds.GUN_FAR.value();
        }, SoundCategory.NEUTRAL, SoundInstance.createRandom());
        this.plane = plane;
        this.kind = kind;
        this.detune = detune;
        this.repeat = true;
        this.repeatDelay = 0;
        this.attenuationType = SoundInstance.AttenuationType.NONE;
        this.volume = 0.01f;
        this.pitch = 1.0f;
        this.relative = kind == Kind.WIND;
        if (!this.relative) {
            this.x = plane.getX();
            this.y = plane.getY();
            this.z = plane.getZ();
        }
    }

    @Override
    public boolean shouldAlwaysPlay() {
        return true;
    }

    @Override
    public boolean canPlay() {
        return !plane.isSilent();
    }

    private static float range(PlaneType t) {
        return switch (t) {
            case DIVE -> 320.0f;
            case MEDIUM -> 420.0f;
            case HEAVY -> 520.0f;
            case FIGHTER_LIGHT, FIGHTER_MID -> 340.0f;
            case FIGHTER_HEAVY -> 380.0f;
        };
    }

    private static double smooth(double a, double b, double x) {
        double t = MathHelper.clamp((x - a) / (b - a), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    @Override
    public void tick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        Entity cam = mc.getCameraEntity();
        if (plane.isRemoved() || cam == null) {
            this.volume *= 0.75f;
            if (++fade > 10 || this.volume < 0.004f) this.setDone();
            return;
        }
        boolean aboard = cam.getVehicle() == plane;
        Vec3d p = plane.getEntityPos().add(0.0, plane.type.axisY, 0.0);
        Vec3d listener = cam.getEyePos();
        double d = p.distanceTo(listener);
        // Doppler: higher while it comes closer, lower once it has passed
        Vec3d vel = new Vec3d(plane.getX() - plane.lastX, plane.getY() - plane.lastY, plane.getZ() - plane.lastZ);
        double radial = d > 0.5 ? vel.dotProduct(listener.subtract(p).multiply(1.0 / d)) : 0.0;
        float doppler = aboard ? 1.0f : (float) MathHelper.clamp(SOUND_SPEED / (SOUND_SPEED - radial), 0.8, 1.25);
        float far = (float) MathHelper.clamp(1.0 - d / range(plane.type), 0.0, 1.0);
        far = far * far;
        float target;
        float basePitch;
        switch (kind) {
            case ENGINE, ENGINE_FAR -> {
                float base = switch (plane.type) {
                    case DIVE -> 1.0f;
                    case MEDIUM -> 0.9f;
                    case HEAVY -> 0.82f;
                    // inline V12s run faster and sing higher than the radials
                    case FIGHTER_LIGHT -> 1.18f;
                    case FIGHTER_MID -> 1.12f;
                    case FIGHTER_HEAVY -> 0.94f;
                };
                float rpm = plane.rpm;
                // close: the full rough engine; a few hundred blocks off: only the deep drone is left
                float nearMix = (float) (1.0 - smooth(50.0, 220.0, d));
                float farMix = (float) smooth(15.0, 110.0, d);
                float mix = kind == Kind.ENGINE ? (aboard ? 1.0f : nearMix) : (aboard ? 0.0f : farMix);
                float loud = kind == Kind.ENGINE ? (aboard ? 0.6f : far) : far * 0.95f;
                target = rpm < 0.02f ? 0.0f : (0.35f + 0.65f * rpm) * loud * mix * (detune != 1.0f ? 0.8f : 1.0f);
                basePitch = base * detune * (0.6f + 0.5f * rpm + (float) plane.speed() * 0.05f);
            }
            case SIREN -> {
                boolean diving = plane.getPitch() > 35.0f && plane.speed() > 1.2 && plane.airborne();
                target = diving ? (float) MathHelper.clamp((plane.speed() - 1.2) / 0.8, 0.2, 1.0) * (aboard ? 0.7f : far) : 0.0f;
                basePitch = (float) (0.75 + (plane.speed() - 1.2) * 0.35);
            }
            case GUNS, GUNS_FAR -> {
                boolean firing = plane.flag(PlaneEntity.F_GUNS);
                float gunRange = kind == Kind.GUNS ? 260.0f : 720.0f;
                float g = (float) MathHelper.clamp(1.0 - d / gunRange, 0.0, 1.0);
                float mix = kind == Kind.GUNS ? (aboard ? 1.0f : (float) (1.0 - smooth(60.0, 200.0, d))) : (aboard ? 0.0f : (float) smooth(30.0, 140.0, d));
                target = firing ? (aboard ? 0.75f : g * g) * mix : 0.0f;
                basePitch = plane.type == PlaneType.FIGHTER_LIGHT ? 1.12f : plane.type == PlaneType.FIGHTER_HEAVY ? 0.94f : 1.0f;
                // guns start and stop at once
                level = firing ? target : level * 0.4f;
                if (!firing && level < 0.01f) this.setDone();
            }
            default -> {
                target = aboard ? (float) MathHelper.clamp((plane.speed() - 0.25) / 1.8, 0.0, 0.55) : 0.0f;
                basePitch = (float) (0.7 + plane.speed() * 0.25);
            }
        }
        if (kind != Kind.GUNS && kind != Kind.GUNS_FAR) level += (target - level) * 0.12f;
        if (!this.relative) {
            this.x = p.x;
            this.y = p.y;
            this.z = p.z;
        }
        this.volume = MathHelper.clamp(level, 0.0f, 1.0f);
        this.pitch = MathHelper.clamp(basePitch * doppler, 0.5f, 2.0f);
        if (kind == Kind.WIND && !aboard && level < 0.005f) this.setDone();
    }
}
