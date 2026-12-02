package com.ballisticops.network;

import com.ballisticops.block.RadarBlock;
import com.ballisticops.block.RadarBlockEntity;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;

public final class RadarService {
    private RadarService() {
    }

    public static void open(ServerWorld world, BlockPos pos, ServerPlayerEntity player) {
        send(world, pos, player, true);
        Fx.soundTo(player, ModSounds.RADAR_PING, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0.6f, 1.0f);
    }

    public static void send(ServerWorld world, BlockPos pos, ServerPlayerEntity player, boolean open) {
        if (!(world.getBlockEntity(pos) instanceof RadarBlockEntity rb)) return;
        ServerPlayNetworking.send(player, new RadarDataPayload(pos, open, rb.tier(), RadarBlock.rangeFor(rb.tier()),
                rb.isEnabled(), rb.isVoiceOn(), rb.voice(), rb.isAlert(), rb.sirens().size(), rb.defenses().size(),
                new ArrayList<>(rb.blips()), rb.isJammed()));
    }

    public static void handle(RadarActionPayload a, ServerPlayerEntity player) {
        if (!(player.getEntityWorld() instanceof ServerWorld world)) return;
        BlockPos pos = a.pos();
        if (player.squaredDistanceTo(Vec3d.ofCenter(pos)) > 12 * 12) return;
        if (!(world.getBlockEntity(pos) instanceof RadarBlockEntity rb)) return;
        switch (a.action()) {
            case RadarActionPayload.TOGGLE_POWER -> rb.setEnabled(!rb.isEnabled());
            case RadarActionPayload.TOGGLE_VOICE -> rb.setVoiceOn(!rb.isVoiceOn());
            case RadarActionPayload.NEXT_VOICE -> rb.setVoice((rb.voice() + 1) % 3);
            case RadarActionPayload.TEST_VOICE -> Fx.soundTo(player, ModSounds.voice(rb.voice()),
                    player.getX(), player.getEyeY(), player.getZ(), 1.0f, 1.0f);
            default -> {
            }
        }
        send(world, pos, player, false);
    }
}
