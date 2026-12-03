package com.ballisticops.registry;

import com.ballisticops.BallisticOps;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

/** Big custom particles: vanilla smoke is far too small for a missile strike. */
public final class ModParticles {
    public static final SimpleParticleType SMOKE_DARK = register("smoke_dark");
    public static final SimpleParticleType SMOKE_LIGHT = register("smoke_light");
    public static final SimpleParticleType DUST_CLOUD = register("dust_cloud");
    public static final SimpleParticleType FLAME_BIG = register("flame_big");
    public static final SimpleParticleType SPLASH = register("splash");
    public static final SimpleParticleType SPARK = register("spark");
    public static final SimpleParticleType SHOCKWAVE = register("shockwave");
    public static final SimpleParticleType FALLOUT = register("fallout");
    public static final SimpleParticleType CONTRAIL = register("contrail");
    public static final SimpleParticleType FAR_GLOW = register("far_glow");
    public static final SimpleParticleType FAR_TRAIL = register("far_trail");
    /** 0.4: dense exhaust trail, shock diamonds in the plume, vapour cone when breaking the sound barrier. */
    public static final SimpleParticleType TRAIL = register("trail");
    public static final SimpleParticleType MACH_DIAMOND = register("mach_diamond");
    public static final SimpleParticleType VAPOR = register("vapor");
    /** 0.4.1: thick trail of the big missiles, glowing fireball, smoke lit from inside, burning debris streaks. */
    public static final SimpleParticleType TRAIL_BIG = register("trail_big");
    public static final SimpleParticleType FIREBALL = register("fireball");
    public static final SimpleParticleType EMBER_SMOKE = register("ember_smoke");
    public static final SimpleParticleType STREAK = register("streak");
    public static final SimpleParticleType STREAK_TAIL = register("streak_tail");
    /** 0.5: trails of the different motors (liquid-fuel Scud, ramjet). */
    public static final SimpleParticleType TRAIL_BROWN = register("trail_brown");
    public static final SimpleParticleType TRAIL_THIN = register("trail_thin");
    /** 0.5 patch: dense explosion-cloud puffs (spawned client side by ExplosionCloud). */
    public static final SimpleParticleType BLAST_SMOKE = register("blast_smoke");
    /** 0.6: irregular wisps of the rocket trails (sprites only, the particles are made by the client). */
    public static final SimpleParticleType TRAIL_WISP = register("trail_wisp");

    private ModParticles() {
    }

    private static SimpleParticleType register(String name) {
        return Registry.register(Registries.PARTICLE_TYPE, BallisticOps.id(name), FabricParticleTypes.simple(true));
    }

    public static void init() {
    }
}
