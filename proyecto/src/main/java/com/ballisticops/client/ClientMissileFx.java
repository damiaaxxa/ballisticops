package com.ballisticops.client;

import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.registry.ModParticles;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

/**
 * Missile trails drawn on the client: engine flame, smoke, a long persistent contrail that drifts
 * with the wind, vapor rings when crossing the cloud layer, and the far-away version (a bright dot
 * with a fat trail) for missiles beyond render distance. Also starts the "incoming" roar.
 */
public final class ClientMissileFx {
    private static final double[] CLOUD_LAYERS = {192.0, 260.0};
    private static final IntOpenHashSet INCOMING_PLAYED = new IntOpenHashSet();
    private static final Random RNG = Random.create();
    private static ClientWorld lastWorld;

    private ClientMissileFx() {
    }

    public static void tick(MinecraftClient c) {
        ClientWorld w = c.world;
        if (w == null || c.player == null) {
            lastWorld = null;
            return;
        }
        if (w != lastWorld) {
            lastWorld = w;
            INCOMING_PLAYED.clear();
            FarMissiles.clear();
        }
        if (c.isPaused()) return;
        for (Entity e : w.getEntities()) {
            if (e instanceof MissileEntity m && !m.isRemoved()) {
                trail(m);
                maybeIncoming(c, m.getId(), new Vec3d(m.getX(), m.getY(), m.getZ()), m.flags(), m.eta());
            }
        }
        FarMissiles.tick();
        for (Int2ObjectMap.Entry<FarMissiles.Entry> en : FarMissiles.all().int2ObjectEntrySet()) {
            int id = en.getIntKey();
            if (w.getEntityById(id) != null) continue;
            FarMissiles.Entry f = en.getValue();
            far(c, f, FarMissiles.position(id));
            maybeIncoming(c, id, FarMissiles.position(id), f.flags, f.eta - f.age);
        }
    }

    /** Where the missile is right now on this client (entity, or far-tracking), or null. */
    public static Vec3d position(int id) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return null;
        Entity e = c.world.getEntityById(id);
        if (e != null && !e.isRemoved()) return new Vec3d(e.getX(), e.getY(), e.getZ());
        return FarMissiles.position(id);
    }

    private static void maybeIncoming(MinecraftClient c, int id, Vec3d pos, int flags, int eta) {
        if (pos == null || INCOMING_PLAYED.contains(id)) return;
        if ((flags & MissileEntity.FLAG_TERMINAL) == 0 || eta < 0 || eta > 100) return;
        if (c.player.squaredDistanceTo(pos) > 700.0 * 700.0) return;
        INCOMING_PLAYED.add(id);
        c.getSoundManager().play(new IncomingSound(id, pos));
    }

    private static void trail(MissileEntity m) {
        MissileTier tier = m.getTier();
        int flags = m.flags();
        Vec3d pos = new Vec3d(m.getX(), m.getY(), m.getZ());
        Vec3d prev = new Vec3d(m.lastX, m.lastY, m.lastZ);
        Vec3d dir = m.getRotationVector();
        if ((flags & MissileEntity.FLAG_WATER) != 0) {
            ClientFx.burst(ParticleTypes.BUBBLE, pos.x, pos.y, pos.z, 6, 0.4, 0.4, 0.4, 0.05);
            ClientFx.burst(ParticleTypes.BUBBLE_COLUMN_UP, pos.x, pos.y, pos.z, 3, 0.3, 0.3, 0.3, 0.05);
            return;
        }
        boolean engine = (flags & MissileEntity.FLAG_ENGINE) != 0;
        if (!engine) {
            // Dead motor: thick black smoke pouring out while it falls.
            ClientFx.spawn(ModParticles.SMOKE_DARK, pos.x, pos.y, pos.z, RNG.nextGaussian() * 0.03, 0.02, RNG.nextGaussian() * 0.03);
            return;
        }
        boolean cruise = tier.profile == MissileTier.Profile.CRUISE;
        boolean boost = m.age < tier.liftTicks + 25;
        for (int i = 0; i < 3; i++) {
            double sp = 0.35 + RNG.nextDouble() * 0.25;
            ClientFx.spawn(ParticleTypes.FLAME, pos.x, pos.y, pos.z, (-dir.x + RNG.nextGaussian() * 0.12) * sp,
                    (-dir.y + RNG.nextGaussian() * 0.12) * sp, (-dir.z + RNG.nextGaussian() * 0.12) * sp);
        }
        if (boost || m.age % 2 == 0) {
            int n = boost ? 3 : 1;
            for (int i = 0; i < n; i++) {
                ClientFx.spawn(ModParticles.FLAME_BIG, pos.x, pos.y, pos.z, -dir.x * 0.5 + RNG.nextGaussian() * 0.08,
                        -dir.y * 0.5 + RNG.nextGaussian() * 0.08, -dir.z * 0.5 + RNG.nextGaussian() * 0.08);
            }
        }
        if (boost) {
            ClientFx.burst(ModParticles.SMOKE_LIGHT, pos.x, pos.y - 0.5, pos.z, 2, 0.6, 0.3, 0.6, 0.06);
            ClientFx.burst(ParticleTypes.LAVA, pos.x, pos.y, pos.z, 1, 0.3, 0.1, 0.3, 0.0);
        }
        // Long-lasting contrail, filled in between the last and the current position.
        double len = pos.distanceTo(prev);
        int puffs = cruise ? 1 : Math.max(1, Math.min(4, (int) Math.ceil(len / 1.6)));
        for (int i = 0; i < puffs; i++) {
            double t = puffs == 1 ? 0.0 : i / (double) puffs;
            Vec3d p = prev.lerp(pos, t).subtract(dir.multiply(1.0));
            ClientFx.spawn(cruise ? ModParticles.SMOKE_LIGHT : ModParticles.CONTRAIL, p.x, p.y, p.z,
                    RNG.nextGaussian() * 0.01, 0.005, RNG.nextGaussian() * 0.01);
        }
        for (double layer : CLOUD_LAYERS) {
            if ((prev.y < layer) != (pos.y < layer)) vaporRing(pos, layer);
        }
    }

    /** Vapor ring when punching through the cloud layer. */
    private static void vaporRing(Vec3d pos, double y) {
        for (int i = 0; i < 18; i++) {
            double a = i * Math.PI * 2 / 18;
            ClientFx.spawn(ModParticles.CONTRAIL, pos.x + Math.cos(a) * 2.5, y, pos.z + Math.sin(a) * 2.5,
                    Math.cos(a) * 0.35, 0.0, Math.sin(a) * 0.35);
        }
    }

    private static void far(MinecraftClient c, FarMissiles.Entry f, Vec3d pos) {
        if (pos == null) return;
        boolean engine = (f.flags & MissileEntity.FLAG_ENGINE) != 0;
        if ((f.flags & MissileEntity.FLAG_WATER) != 0) return;
        if (engine) ClientFx.spawn(ModParticles.FAR_GLOW, pos.x, pos.y, pos.z, 0, 0, 0);
        Vec3d from = f.lastDrawn == null ? pos : f.lastDrawn;
        double len = from.distanceTo(pos);
        int n = Math.max(1, Math.min(4, (int) Math.ceil(len / 3.0)));
        for (int i = 0; i < n; i++) {
            Vec3d p = from.lerp(pos, (i + 1) / (double) n);
            ClientFx.spawn(engine ? ModParticles.FAR_TRAIL : ModParticles.SMOKE_DARK, p.x, p.y, p.z, 0, 0.003, 0);
        }
        f.lastDrawn = pos;
    }
}
