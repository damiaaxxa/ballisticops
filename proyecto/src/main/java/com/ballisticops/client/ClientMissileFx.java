package com.ballisticops.client;

import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.Iterator;

/**
 * Everything a missile looks and sounds like on the client:
 * - engine flame with shock diamonds, a dense exhaust trail that swells and drifts with the wind,
 *   vapour rings through the cloud layer, and the far-away version (glow + fat trail);
 * - the flight sound (two layers, speed-of-sound delay, Doppler, louder behind the missile);
 * - breaking the sound barrier: vapour cone, and a sonic boom when the shock cone reaches you
 *   (a supersonic missile is silent until then);
 * - the "tearing" whoosh when one passes close, and the terminal "incoming" roar.
 */
public final class ClientMissileFx {
    private static final double[] CLOUD_LAYERS = {192.0, 260.0};
    /** Real speed of sound, blocks per tick (343 m/s). Used for the delay of what you hear. */
    public static final double SOUND_SPEED = 17.0;
    /** Speed (blocks/tick) at which a missile counts as Mach 1 in game scale. */
    public static final double MACH1 = 2.4;
    /** Doppler is exaggerated a little (game missiles are slower than real ones) so a pass sounds like the real thing. */
    private static final double DOPPLER_C = 14.0;
    private static final int HISTORY = 96;

    private static final IntOpenHashSet INCOMING_PLAYED = new IntOpenHashSet();
    private static final Int2ObjectOpenHashMap<Track> TRACKS = new Int2ObjectOpenHashMap<>();
    private static final Random RNG = Random.create();
    private static ClientWorld lastWorld;

    private ClientMissileFx() {
    }

    /** Client-side state of one missile, shared with its looping sounds. */
    public static final class Track {
        float volScale = 1.0f;
        final int id;
        final MissileTier tier;
        private final Vec3d[] hist = new Vec3d[HISTORY];
        private int head = -1;
        private int count;
        int missing;
        int flags = MissileEntity.FLAG_ENGINE;
        double speed;
        Vec3d dir = new Vec3d(0, 1, 0);
        Vec3d vel = Vec3d.ZERO;
        double mach;
        boolean wasSupersonic;
        int supersonicTicks;
        boolean boomed;
        int boomAt = -1;
        int vaporTicks;
        double lastHeardDist = -1;
        double lastTrueDist = -1;
        boolean approaching;
        boolean whooshed;
        float engine = 0.0f;
        float silence = 1.0f;
        // read by the sound instances
        public volatile boolean gone;
        public Vec3d soundPos;
        public float doppler = 1.0f;
        public float volNear;
        public float volFar;

        Track(int id, MissileTier tier, Vec3d pos) {
            this.id = id;
            this.tier = tier;
            this.soundPos = pos;
            push(pos);
        }

        void push(Vec3d p) {
            head = (head + 1) % HISTORY;
            hist[head] = p;
            if (count < HISTORY) count++;
        }

        /** Position k ticks ago (k = 0 is now). */
        Vec3d at(int k) {
            k = Math.min(k, count - 1);
            return hist[Math.floorMod(head - k, HISTORY)];
        }

        Vec3d now() {
            return at(0);
        }
    }

    public static void tick(MinecraftClient c) {
        ClientWorld w = c.world;
        if (w == null || c.player == null) {
            lastWorld = null;
            stopAll();
            return;
        }
        if (w != lastWorld) {
            lastWorld = w;
            INCOMING_PLAYED.clear();
            FarMissiles.clear();
            stopAll();
        }
        if (c.isPaused()) return;
        Vec3d ear = new Vec3d(c.player.getX(), c.player.getEyeY(), c.player.getZ());

        IntOpenHashSet seen = new IntOpenHashSet();
        for (Entity e : w.getEntities()) {
            if (e instanceof MissileEntity m && !m.isRemoved()) {
                seen.add(m.getId());
                Track t = track(c, m.getId(), m.getTier(), new Vec3d(m.getX(), m.getY(), m.getZ()));
                t.flags = m.flags();
                update(c, t, ear);
                trail(m, t);
                maybeIncoming(c, m.getId(), t.now(), m.flags(), m.eta());
            }
        }
        FarMissiles.tick();
        for (Int2ObjectMap.Entry<FarMissiles.Entry> en : FarMissiles.all().int2ObjectEntrySet()) {
            int id = en.getIntKey();
            if (seen.contains(id) || w.getEntityById(id) != null) continue;
            FarMissiles.Entry f = en.getValue();
            Vec3d p = FarMissiles.position(id);
            if (p == null) continue;
            MissileTier tier = MissileTier.byIndex(f.tier);
            if (tier == null) tier = MissileTier.STRIKER;
            seen.add(id);
            Track t = track(c, id, tier, p);
            t.flags = f.flags;
            update(c, t, ear);
            far(f, p);
            maybeIncoming(c, id, p, f.flags, f.eta - f.age);
        }
        // Missiles we have lost (impact, out of range): end their sounds gracefully.
        Iterator<Int2ObjectMap.Entry<Track>> it = TRACKS.int2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            Track t = it.next().getValue();
            if (seen.contains(t.id)) {
                t.missing = 0;
                continue;
            }
            if (++t.missing > 3) {
                t.gone = true;
                it.remove();
            }
        }
    }

    private static void stopAll() {
        for (Track t : TRACKS.values()) t.gone = true;
        TRACKS.clear();
    }

    private static Track track(MinecraftClient c, int id, MissileTier tier, Vec3d pos) {
        Track t = TRACKS.get(id);
        if (t == null) {
            t = new Track(id, tier, pos);
            TRACKS.put(id, t);
            // 0.5: every missile uses the deep MK3 roar (only a touch higher for the small ones).
            // Higher pitches plus Doppler turned into a whistle, and the short jet loop was audibly repeating.
            float base = tier.huge() ? 0.76f : tier.big() ? 0.79f : 0.82f;
            if (tier.profile == MissileTier.Profile.CRUISE && tier.maxSpeed < MACH1) t.volScale = 0.65f;
            c.getSoundManager().play(new MissileFlightSound(ModSounds.ROCKET_LOOP.value(), t, false, base));
            c.getSoundManager().play(new MissileFlightSound(ModSounds.ROCKET_FAR.value(), t, true, base));
            return t;
        }
        t.push(pos);
        return t;
    }

    /** Live telemetry for the laptop: {altitude (Y), Mach number}, or null if the missile isn't tracked. */
    public static double[] telemetry(int id) {
        Track t = TRACKS.get(id);
        if (t == null) return null;
        return new double[]{t.now().y, t.mach};
    }

    /** Where the missile is right now on this client (entity, or far-tracking), or null. */
    public static Vec3d position(int id) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return null;
        Entity e = c.world.getEntityById(id);
        if (e != null && !e.isRemoved()) return new Vec3d(e.getX(), e.getY(), e.getZ());
        return FarMissiles.position(id);
    }

    // ------------------------------------------------------------------ sound & shock waves

    private static void update(MinecraftClient c, Track t, Vec3d ear) {
        Vec3d now = t.now();
        Vec3d prev = t.at(1);
        Vec3d step = now.subtract(prev);
        double sp = step.length();
        if (t.count > 1) {
            t.speed += (sp - t.speed) * 0.5;
            t.vel = step;
            if (sp > 0.05) t.dir = step.multiply(1.0 / sp);
        }
        boolean engineOn = (t.flags & MissileEntity.FLAG_ENGINE) != 0 && (t.flags & MissileEntity.FLAG_WATER) == 0;
        // only the small booster is burning at first: much quieter until the main motor lights
        boolean boosting = (t.flags & MissileEntity.FLAG_BOOST) != 0;
        t.engine += ((engineOn ? (boosting ? 0.42f : 1.0f) : 0.0f) - t.engine) * (boosting ? 0.12f : 0.25f);

        // What you hear now left the missile some ticks ago (speed of sound).
        Vec3d heard = now;
        for (int k = 1; k < t.count; k++) {
            Vec3d p = t.at(k);
            if (p.distanceTo(ear) <= SOUND_SPEED * k) {
                heard = p;
                break;
            }
            heard = p;
        }
        t.soundPos = heard;
        double d = heard.distanceTo(ear);
        if (t.lastHeardDist >= 0) {
            double vr = d - t.lastHeardDist;
            float target = (float) MathHelper.clamp(DOPPLER_C / (DOPPLER_C + vr), 0.72, 1.32);
            t.doppler += (target - t.doppler) * 0.3f;
        }
        t.lastHeardDist = d;

        // Mach number (game scale) and the shock cone trailing behind a supersonic missile.
        t.mach = t.speed / MACH1;
        double trueDist = now.distanceTo(ear);
        boolean inside = true;
        if (t.mach > 1.0) {
            Vec3d toEar = ear.subtract(now);
            double len = toEar.length();
            double cosBehind = len < 1.0E-3 ? 1.0 : -toEar.dotProduct(t.dir) / len;
            double cosMu = Math.sqrt(Math.max(0.0, 1.0 - 1.0 / (t.mach * t.mach)));
            inside = cosBehind > cosMu;
        }
        t.supersonicTicks = t.mach > 1.0 ? t.supersonicTicks + 1 : 0;
        boolean supersonic = t.supersonicTicks >= 3;
        if (supersonic && !t.wasSupersonic) {
            // Breaking the sound barrier: vapour cone now, a boom for everybody close or behind it.
            t.vaporTicks = 24;
            if (!t.boomed && (inside || trueDist < 260)) scheduleBoom(t, trueDist);
        }
        if (supersonic && inside && !t.boomed && trueDist < 900) scheduleBoom(t, 0);
        t.wasSupersonic = supersonic;
        if (t.boomAt >= 0 && --t.boomAt <= 0) {
            t.boomAt = -1;
            boom(c, t, trueDist);
        }
        if (t.vaporTicks > 0) {
            t.vaporTicks--;
            vaporCone(t);
        }
        // Silent approach: in front of a supersonic missile nothing has reached you yet.
        float silenceTarget = supersonic && !inside && !t.boomed ? 0.06f : 1.0f;
        t.silence += (silenceTarget - t.silence) * (silenceTarget > t.silence ? 0.5f : 0.2f);

        // Louder behind the missile (the exhaust side) than in front of it.
        Vec3d fromMissile = ear.subtract(heard);
        double fl = fromMissile.length();
        double rear = fl < 1.0E-3 ? 1.0 : -fromMissile.dotProduct(t.dir) / fl;
        float directivity = (float) (0.58 + 0.42 * (0.5 + 0.5 * rear));

        double reach = t.tier.huge() ? 1.35 : t.tier.big() ? 1.15 : 1.0;
        double near = Math.pow(MathHelper.clamp(1.0 - d / (300.0 * reach), 0.0, 1.0), 1.5);
        double farBody = 0.35 + 0.65 * smooth(30.0, 160.0, d);
        double far = farBody * Math.pow(MathHelper.clamp(1.0 - d / (1100.0 * reach), 0.0, 1.0), 1.3) * 0.9;
        float common = t.engine * t.silence * directivity * t.volScale;
        t.volNear = (float) (near * common);
        t.volFar = (float) (far * common);

        // The tearing whoosh when it goes past close by (after its closest approach).
        if (t.lastTrueDist >= 0) {
            boolean approaching = trueDist < t.lastTrueDist;
            if (t.approaching && !approaching && !t.whooshed && trueDist < 56 && engineOn && t.speed > 0.8) {
                t.whooshed = true;
                float vol = (float) MathHelper.clamp(1.15 - trueDist / 56.0, 0.25, 1.0) * t.silence;
                c.getSoundManager().play(new OneShotSound(ModSounds.FLYBY_WHOOSH.value(), now, vol,
                        0.9f + RNG.nextFloat() * 0.15f));
            }
            t.approaching = approaching;
        }
        t.lastTrueDist = trueDist;
    }

    private static double smooth(double a, double b, double x) {
        double t = MathHelper.clamp((x - a) / (b - a), 0.0, 1.0);
        return t * t * (3 - 2 * t);
    }

    private static void scheduleBoom(Track t, double dist) {
        t.boomed = true;
        t.boomAt = Math.max(1, (int) (dist / SOUND_SPEED));
    }

    private static void boom(MinecraftClient c, Track t, double d) {
        if (d > 1100) return;
        float vol = (float) MathHelper.clamp(1.12 - d / 900.0, 0.18, 1.0);
        float pitch = (t.tier.huge() ? 0.82f : 0.95f) + RNG.nextFloat() * 0.1f;
        Vec3d from = t.now();
        c.getSoundManager().play(new OneShotSound(ModSounds.SONIC_BOOM.value(), from, vol, pitch));
        if (d < 320) CameraShake.add((float) (0.45 * (1.0 - d / 320.0)), 14);
    }

    /** Condensation collar around the body while the missile goes through Mach 1. */
    private static void vaporCone(Track t) {
        Vec3d pos = t.now();
        Vec3d dir = t.dir;
        Vec3d side = Math.abs(dir.y) < 0.9 ? dir.crossProduct(new Vec3d(0, 1, 0)).normalize() : dir.crossProduct(new Vec3d(1, 0, 0)).normalize();
        Vec3d up = dir.crossProduct(side).normalize();
        int len = Math.max(1, t.tier.segments);
        // the collar sits around the widest part, a bit behind the nose, flaring backwards
        for (int ring = 0; ring < 3; ring++) {
            double along = len * 0.55 - ring * 0.6;
            double radius = 0.55 + ring * 0.35 + (t.tier.huge() ? 0.4 : 0.0);
            int n = 10 + ring * 3;
            double off = RNG.nextDouble() * Math.PI * 2;
            for (int i = 0; i < n; i++) {
                double a = off + i * Math.PI * 2 / n;
                Vec3d radial = side.multiply(Math.cos(a)).add(up.multiply(Math.sin(a)));
                Vec3d p = pos.add(dir.multiply(along)).add(radial.multiply(radius));
                Vec3d v = t.vel.multiply(0.82).add(radial.multiply(0.06));
                ClientFx.spawn(ModParticles.VAPOR, p.x, p.y, p.z, v.x, v.y, v.z);
            }
        }
    }

    // ------------------------------------------------------------------ incoming roar

    private static void maybeIncoming(MinecraftClient c, int id, Vec3d pos, int flags, int eta) {
        if (pos == null || INCOMING_PLAYED.contains(id)) return;
        if ((flags & MissileEntity.FLAG_TERMINAL) == 0 || eta < 0 || eta > 100) return;
        if (c.player.squaredDistanceTo(pos) > 700.0 * 700.0) return;
        INCOMING_PLAYED.add(id);
        c.getSoundManager().play(new IncomingSound(id, pos));
    }

    // ------------------------------------------------------------------ visuals

    private static void trail(MissileEntity m, Track t) {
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
        if ((flags & MissileEntity.FLAG_RV) != 0) {
            // MIRV warhead coming back down: white-hot nose and a thin bright streak behind it
            Vec3d v = pos.subtract(prev);
            double len = v.length();
            int n = MathHelper.clamp((int) Math.ceil(len / 0.6), 1, 12);
            for (int i = 0; i < n; i++) {
                Vec3d p = prev.lerp(pos, (i + RNG.nextDouble()) / n);
                ClientFx.spawn(ModParticles.STREAK_TAIL, p.x, p.y, p.z, 0, 0, 0);
            }
            if (len > 1.2) {
                Vec3d nose = pos.add(dir.multiply(m.renderSegments() * 0.6));
                ClientFx.spawn(ModParticles.FLAME_BIG, nose.x, nose.y, nose.z, v.x * 0.5, v.y * 0.5, v.z * 0.5);
            }
            return;
        }
        if (!engine) {
            if ((flags & MissileEntity.FLAG_FAILED) != 0) {
                // Dead motor: thick black smoke pouring out while it falls.
                ClientFx.spawn(ModParticles.SMOKE_DARK, pos.x, pos.y, pos.z, RNG.nextGaussian() * 0.03, 0.02, RNG.nextGaussian() * 0.03);
            } else {
                // Cold launch: only wisps of ejection gas until the motor lights.
                ClientFx.spawn(ModParticles.SMOKE_LIGHT, pos.x, pos.y - 0.3, pos.z, RNG.nextGaussian() * 0.05, -0.05, RNG.nextGaussian() * 0.05);
            }
            return;
        }
        boolean cruise = tier.profile == MissileTier.Profile.CRUISE;
        // (0.4.1) the flame itself and the shock diamonds are drawn by the renderer as one glowing plume
        boolean boost = (flags & MissileEntity.FLAG_BOOST) != 0;
        boolean burst = (flags & MissileEntity.FLAG_MAIN_BURST) != 0;
        double scale = tier.huge() ? 1.6 : tier.big() ? 1.2 : 1.0;
        Vec3d vel = pos.subtract(prev);
        if (boost || burst) {
            // turbulent fire licking out of the end of the flame while it's still near the ground
            double reach = m.renderSegments() * (boost ? 0.8 : 2.2);
            Vec3d end = pos.subtract(dir.multiply(reach));
            ClientFx.spawn(ModParticles.FLAME_BIG, end.x, end.y, end.z, -dir.x * 0.35 + RNG.nextGaussian() * 0.08,
                    -dir.y * 0.35 + RNG.nextGaussian() * 0.08, -dir.z * 0.35 + RNG.nextGaussian() * 0.08);
        }
        // Re-entry: ICBM-class warheads coming back down fast glow and shed a fiery wake from the nose.
        if (tier.huge() && dir.y < -0.35 && t.speed > 2.2 && pos.y > 80) {
            Vec3d nose = pos.add(dir.multiply(m.renderSegments()));
            for (int i = 0; i < 3; i++) {
                ClientFx.spawn(ModParticles.FLAME_BIG, nose.x + RNG.nextGaussian() * 0.2, nose.y + RNG.nextGaussian() * 0.2,
                        nose.z + RNG.nextGaussian() * 0.2, vel.x * 0.6, vel.y * 0.6, vel.z * 0.6);
            }
            ClientFx.spawn(ModParticles.SPARK, nose.x, nose.y, nose.z, -dir.x * 0.3 + RNG.nextGaussian() * 0.1,
                    -dir.y * 0.3, -dir.z * 0.3 + RNG.nextGaussian() * 0.1);
        }
        if (boost) {
            ClientFx.burst(ModParticles.SMOKE_LIGHT, pos.x, pos.y - 0.5, pos.z, 2, 0.6, 0.3, 0.6, 0.06);
        }
        // Dense exhaust trail, filled in along the whole distance covered this tick (no gaps or "beads").
        MinecraftClient c = MinecraftClient.getInstance();
        double camDist = c.player == null ? 0 : Math.sqrt(c.player.squaredDistanceTo(pos));
        double spacing = (cruise && tier.maxSpeed < MACH1 ? 1.4 : 0.42) * (camDist > 160 ? 2.2 : camDist > 80 ? 1.4 : 1.0) * BallisticOpsConfig.trailSpacing();
        double len = pos.distanceTo(prev);
        int puffs = MathHelper.clamp((int) Math.ceil(len / spacing), 1, 24);
        Vec3d nozzle = dir.multiply(-(0.9 + 0.5 * scale));
        // thick white exhaust for the big motors and for everybody right after ignition
        boolean thick = !boost && (tier.big() || burst) && !(cruise && tier.maxSpeed < MACH1);
        // 0.5: each motor leaves its own kind of trail
        // 0.6: irregular wisps that merge into one ribbon, lit orange behind the flame, twisted by turbulence
        com.ballisticops.client.particle.TrailParticle.Kind kind = thick ? com.ballisticops.client.particle.TrailParticle.Kind.BIG
                : com.ballisticops.client.particle.TrailParticle.Kind.WHITE;
        if (!boost && tier == MissileTier.STRIKER) kind = com.ballisticops.client.particle.TrailParticle.Kind.BROWN;   // liquid fuel (Scud)
        if (!boost && tier == MissileTier.SUPERSONIC) kind = com.ballisticops.client.particle.TrailParticle.Kind.THIN; // ramjet: a thin line
        if (!boost && cruise && tier.maxSpeed < MACH1) puffs = 0;                          // turbojet: almost invisible
        double phase = (m.getId() * 0.6180339887) % 1.0 * 100.0;
        double glowReach = 2.5 + 1.5 * scale;
        for (int i = 0; i < puffs; i++) {
            double f = (i + RNG.nextDouble()) / puffs;
            Vec3d p = prev.lerp(pos, f).add(nozzle);
            double j = 0.08 * scale;
            // how long this piece stays in the light of the flame
            double fromFlame = (1.0 - f) * len;
            int hot = fromFlame < glowReach ? (int) MathHelper.clamp((glowReach - fromFlame) / Math.max(0.3, len) + 2.0, 2.0, 14.0) : 0;
            com.ballisticops.client.particle.TrailParticle.spawn(kind, p.x + RNG.nextGaussian() * j, p.y + RNG.nextGaussian() * j,
                    p.z + RNG.nextGaussian() * j, -dir.x * 0.04 + RNG.nextGaussian() * 0.008, -dir.y * 0.04 + 0.003,
                    -dir.z * 0.04 + RNG.nextGaussian() * 0.008, scale >= 1.2 ? 1.0 + (scale - 1.0) * 0.5 : 1.0, hot, phase);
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

    private static void far(FarMissiles.Entry f, Vec3d pos) {
        boolean engine = (f.flags & MissileEntity.FLAG_ENGINE) != 0;
        if ((f.flags & MissileEntity.FLAG_WATER) != 0) return;
        if (engine) ClientFx.spawn(ModParticles.FAR_GLOW, pos.x, pos.y, pos.z, 0, 0, 0);
        Vec3d from = f.lastDrawn == null ? pos : f.lastDrawn;
        double len = from.distanceTo(pos);
        int n = Math.max(1, Math.min(6, (int) Math.ceil(len / 2.2)));
        for (int i = 0; i < n; i++) {
            Vec3d p = from.lerp(pos, (i + 1) / (double) n);
            ClientFx.spawn(engine ? ModParticles.FAR_TRAIL : ModParticles.SMOKE_DARK, p.x, p.y, p.z, 0, 0.003, 0);
        }
        f.lastDrawn = pos;
    }
}
