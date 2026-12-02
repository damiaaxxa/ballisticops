package com.ballisticops.util;

import com.ballisticops.registry.ModItems;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** Invisible signal cables, drawn only for players wearing or holding Signal Goggles. */
public final class LinkFx {
    private LinkFx() {
    }

    public static boolean hasGoggles(ServerPlayerEntity p) {
        return p.getEquippedStack(EquipmentSlot.HEAD).isOf(ModItems.SIGNAL_GOGGLES)
                || p.getMainHandStack().isOf(ModItems.SIGNAL_GOGGLES)
                || p.getOffHandStack().isOf(ModItems.SIGNAL_GOGGLES);
    }

    public static void tick(ServerWorld w, BlockPos origin, List<BlockPos> targets, ParticleEffect line) {
        if (targets.isEmpty() || w.getTime() % 5 != 0) return;
        Vec3d from = Vec3d.ofCenter(origin).add(0, 0.1, 0);
        for (ServerPlayerEntity player : w.getPlayers()) {
            if (player.squaredDistanceTo(from) > 96 * 96 || !hasGoggles(player)) continue;
            for (BlockPos t : targets) draw(w, player, from, Vec3d.ofCenter(t).add(0, 0.6, 0), line);
        }
    }

    private static void draw(ServerWorld w, ServerPlayerEntity p, Vec3d a, Vec3d b, ParticleEffect line) {
        Vec3d d = b.subtract(a);
        double len = d.length();
        if (len < 0.5) return;
        int steps = Math.min(180, (int) (len / 0.6));
        for (int i = 0; i <= steps; i++) {
            Vec3d q = a.add(d.multiply(i / (double) steps));
            if (p.squaredDistanceTo(q) > 64 * 64) continue;
            Fx.particlesTo(p, line, q.x, q.y, q.z, 0, 0, 0, 0, 0);
        }
        double t = (w.getTime() % 40) / 40.0;
        Vec3d pulse = a.add(d.multiply(t));
        Fx.particlesTo(p, ParticleTypes.END_ROD, pulse.x, pulse.y, pulse.z, 0, 0, 0, 0, 0);
        for (int i = 0; i < 3; i++) {
            Fx.particlesTo(p, line, b.x, b.y + 0.6 + i * 0.5, b.z, 0, 0, 0, 0, 0);
        }
    }
}
