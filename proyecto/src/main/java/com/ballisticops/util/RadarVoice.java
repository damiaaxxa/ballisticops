package com.ballisticops.util;

import com.ballisticops.block.RadarBlockEntity;
import com.ballisticops.block.SirenBlockEntity;
import com.ballisticops.item.RadioItem;
import com.ballisticops.network.WarningPayload;
import com.ballisticops.registry.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * 0.6: the radar's voice. Each line is heard from the radar and from the loudspeakers of its sirens, about 200
 * blocks around and fading with the distance, in the language of each player (Spanish or English), and on every
 * radio tuned to that radar wherever its owner is.
 */
public final class RadarVoice {
    public static final int DETECTED = 0;
    public static final int LAUNCH = 1;
    public static final int IMPACT30 = 2;
    public static final int IMPACT20 = 3;
    public static final int IMPACT10 = 4;
    public static final int N5 = 5;
    public static final int N1 = 9;
    public static final int INTERCEPTED = 10;
    public static final int CLEAR = 11;
    // launch pad
    public static final int SEQUENCE = 12;
    public static final int HATCH = 13;
    public static final int LIFTOFF = 14;
    public static final int ABORT = 15;

    /** How far the voice and the alarm carry. */
    public static final double RANGE = 200.0;

    /** Length of each line in ticks, same order as {@link ModSounds#RADAR_LINES}. */
    private static final int[] DURATION = {28, 69, 38, 34, 66, 18, 15, 12, 12, 16, 32, 19, 50, 40, 34, 32};

    private RadarVoice() {
    }

    public static int duration(int line) {
        return line >= 0 && line < DURATION.length ? DURATION[line] : 30;
    }

    /** 0 = English, 1 = Spanish (from the player's game language). */
    public static int lang(ServerPlayerEntity p) {
        String l = p.getClientOptions().language();
        return l != null && l.toLowerCase().startsWith("es") ? 1 : 0;
    }

    private static List<Vec3d> sources(ServerWorld world, RadarBlockEntity radar) {
        List<Vec3d> out = new ArrayList<>();
        out.add(Vec3d.ofCenter(radar.getPos()).add(0.0, 1.0, 0.0));
        if (radar.isSirenOn()) {
            for (BlockPos s : radar.sirens()) {
                if (world.getBlockEntity(s) instanceof SirenBlockEntity) out.add(Vec3d.ofCenter(s));
            }
        }
        return out;
    }

    private static Vec3d nearest(List<Vec3d> sources, ServerPlayerEntity p) {
        Vec3d best = null;
        double bd = Double.MAX_VALUE;
        for (Vec3d s : sources) {
            double d = p.squaredDistanceTo(s.x, s.y, s.z);
            if (d < bd) {
                bd = d;
                best = s;
            }
        }
        return best;
    }

    private static float loudness(double d) {
        if (d >= RANGE) return 0.0f;
        return (float) Math.pow(1.0 - d / RANGE, 1.1);
    }

    public static void say(ServerWorld world, RadarBlockEntity radar, int line) {
        List<Vec3d> src = sources(world, radar);
        for (ServerPlayerEntity p : world.getPlayers()) {
            Vec3d s = nearest(src, p);
            double d = s == null ? Double.MAX_VALUE : Math.sqrt(p.squaredDistanceTo(s.x, s.y, s.z));
            float v = loudness(d);
            int lang = lang(p);
            if (v > 0.03f) Fx.soundFrom(p, ModSounds.radarLine(lang, radar.voice(), line), s, v, 1.0f);
            if (v < 0.5f && RadioItem.tunedTo(p, world, radar.getPos())) {
                // the radio crackles, then the same voice comes out of it
                Fx.soundTo(p, ModSounds.RADIO_SQUELCH, p.getX(), p.getEyeY(), p.getZ(), 0.5f, 1.0f);
                Fx.soundTo(p, ModSounds.radarLine(lang, radar.voice(), line), p.getX(), p.getEyeY(), p.getZ(), 0.8f, 1.0f);
                p.sendMessage(Text.literal("[RADIO] ").formatted(Formatting.GOLD)
                        .append(Text.translatable("radio.ballisticops." + ModSounds.RADAR_LINES[line]).formatted(Formatting.YELLOW)), true);
            }
        }
    }

    /** A line said from one place (the launch control of a pad), heard {@code range} blocks around. */
    public static void sayAt(ServerWorld world, Vec3d at, int voice, int line, double range) {
        for (ServerPlayerEntity p : world.getPlayers()) {
            double d = Math.sqrt(p.squaredDistanceTo(at.x, at.y, at.z));
            if (d >= range) continue;
            float v = (float) Math.pow(1.0 - d / range, 1.1);
            if (v > 0.03f) Fx.soundFrom(p, ModSounds.radarLine(lang(p), voice, line), at, v, 1.0f);
        }
    }

    /** The launch alarm (MK IV / MK V early warning). */
    public static void alarm(ServerWorld world, RadarBlockEntity radar) {
        List<Vec3d> src = sources(world, radar);
        for (ServerPlayerEntity p : world.getPlayers()) {
            Vec3d s = nearest(src, p);
            double d = s == null ? Double.MAX_VALUE : Math.sqrt(p.squaredDistanceTo(s.x, s.y, s.z));
            float v = loudness(d);
            if (v > 0.03f) Fx.soundFrom(p, ModSounds.ALARM, s, v, 1.0f);
            else if (RadioItem.tunedTo(p, world, radar.getPos())) Fx.soundTo(p, ModSounds.ALARM, p.getX(), p.getEyeY(), p.getZ(), 0.5f, 1.0f);
        }
    }

    /** The red INCOMING banner on the screen of everybody with a radio tuned to this radar. */
    public static void radioWarning(ServerWorld world, RadarBlockEntity radar, int eta, String label) {
        for (ServerPlayerEntity p : world.getPlayers()) {
            if (RadioItem.tunedTo(p, world, radar.getPos())) ServerPlayNetworking.send(p, new WarningPayload(eta, label));
        }
    }
}
