package com.ballisticops.util;

import com.ballisticops.network.FlashPayload;
import com.ballisticops.network.ShakePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.OverlayMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Particle / sound / title / camera-shake helpers that send packets directly to players. */
public final class Fx {
    private Fx() {
    }

    public static void particles(ServerWorld world, ParticleEffect effect, double x, double y, double z, int count,
                                 double dx, double dy, double dz, double speed, double range, boolean important) {
        ParticleS2CPacket packet = new ParticleS2CPacket(effect, true, important, x, y, z,
                (float) dx, (float) dy, (float) dz, (float) speed, count);
        double r2 = range * range;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.squaredDistanceTo(x, y, z) <= r2) player.networkHandler.sendPacket(packet);
        }
    }

    public static void particlesTo(ServerPlayerEntity player, ParticleEffect effect, double x, double y, double z, int count,
                                   double dx, double dy, double dz, double speed) {
        player.networkHandler.sendPacket(new ParticleS2CPacket(effect, true, false, x, y, z,
                (float) dx, (float) dy, (float) dz, (float) speed, count));
    }

    public static void soundTo(ServerPlayerEntity player, RegistryEntry<SoundEvent> sound, double x, double y, double z, float volume, float pitch) {
        player.networkHandler.sendPacket(new PlaySoundS2CPacket(sound, SoundCategory.BLOCKS, x, y, z, volume, pitch, player.getRandom().nextLong()));
    }

    public static void soundTo(ServerPlayerEntity player, SoundEvent sound, double x, double y, double z, float volume, float pitch) {
        soundTo(player, Registries.SOUND_EVENT.getEntry(sound), x, y, z, volume, pitch);
    }

    /**
     * Plays the sound 2 blocks in front of the player's head, in the direction of the source.
     * Loudness is then controlled only by {@code volume}, so we can hear things hundreds of blocks away.
     */
    public static void soundFrom(ServerPlayerEntity player, RegistryEntry<SoundEvent> sound, Vec3d source, float volume, float pitch) {
        Vec3d head = new Vec3d(player.getX(), player.getEyeY(), player.getZ());
        Vec3d d = source.subtract(head);
        double len = d.length();
        if (SoundCompat.hasPhysics(player) && len > 2.0) {
            // Sound Physics Remastered on that client: play it where it really happens, with the volume that gives the
            // same loudness through vanilla linear attenuation (loudness = 1 - distance / (16 * volume)).
            float v = MathHelper.clamp(volume, 0.0f, 0.95f);
            double plain = 16.0 * (1.0 - v);
            float vol = len < plain ? (float) (v / (1.0 - len / 16.0)) : (float) (len / (16.0 * (1.0 - v)));
            soundTo(player, sound, source.x, source.y, source.z, Math.max(0.01f, vol), pitch);
            return;
        }
        Vec3d at = len > 2.0 ? head.add(d.multiply(2.0 / len)) : source;
        soundTo(player, sound, at.x, at.y, at.z, MathHelper.clamp(volume, 0.0f, 1.0f), pitch);
    }

    public static void soundFrom(ServerPlayerEntity player, SoundEvent sound, Vec3d source, float volume, float pitch) {
        soundFrom(player, Registries.SOUND_EVENT.getEntry(sound), source, volume, pitch);
    }

    public static void soundAround(ServerWorld world, Vec3d source, RegistryEntry<SoundEvent> sound, double range, float volume, float pitch) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            double d = Math.sqrt(player.squaredDistanceTo(source.x, source.y, source.z));
            if (d > range) continue;
            float v = (float) (volume * Math.pow(1.0 - d / range, 1.25));
            if (v < 0.02f) continue;
            soundFrom(player, sound, source, v, pitch);
        }
    }

    public static void soundAround(ServerWorld world, Vec3d source, SoundEvent sound, double range, float volume, float pitch) {
        soundAround(world, source, Registries.SOUND_EVENT.getEntry(sound), range, volume, pitch);
    }

    public static void title(ServerPlayerEntity player, Text title, Text subtitle, int fadeIn, int stay, int fadeOut) {
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(fadeIn, stay, fadeOut));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
        player.networkHandler.sendPacket(new TitleS2CPacket(title));
    }

    public static void titleAround(ServerWorld world, Vec3d c, double range, Text title, Text subtitle, int fadeIn, int stay, int fadeOut) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.squaredDistanceTo(c.x, c.y, c.z) <= range * range) title(player, title, subtitle, fadeIn, stay, fadeOut);
        }
    }

    public static void actionBar(PlayerEntity player, Text text) {
        if (player instanceof ServerPlayerEntity sp) sp.networkHandler.sendPacket(new OverlayMessageS2CPacket(text));
    }

    public static void shake(ServerPlayerEntity player, float intensity, int duration) {
        if (intensity > 0.02f) ServerPlayNetworking.send(player, new ShakePayload(intensity, duration));
    }

    public static void shakeAround(ServerWorld world, Vec3d c, double range, float intensity, int duration) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            double d = Math.sqrt(player.squaredDistanceTo(c.x, c.y, c.z));
            if (d > range) continue;
            shake(player, (float) (intensity * Math.pow(1.0 - d / range, 1.3)), duration);
        }
    }

    /** White-out flash. intensity 0..1, hold = ticks at full strength, fade = ticks to fade away. */
    public static void flash(ServerPlayerEntity player, float intensity, int hold, int fade) {
        if (intensity > 0.02f) ServerPlayNetworking.send(player, new FlashPayload(Math.min(1.0f, intensity), hold, fade));
    }
}
