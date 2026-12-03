package com.ballisticops.vehicle;

import com.ballisticops.ServerConfig;
import com.ballisticops.missile.BombEntity;
import com.ballisticops.missile.MissileEntity;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 0.6: the bullets of the fighters' guns, simulated on the server without entities (hundreds fly at once in a
 * dogfight). Each tick a bullet sweeps its path against blocks, water and entities; what it hits first takes it.
 * The players see tracers spawned by their own client from the plane's "guns firing" flag.
 */
public final class Bullets {
    /** Muzzle velocity in blocks per tick (the plane's own speed is added). */
    public static final double SPEED = 22.0;
    public static final int LIFE = 22;
    public static final double GRAVITY = 0.02;

    private static final class Bullet {
        Vec3d pos;
        Vec3d vel;
        final PlaneEntity plane;
        final float damage;
        int life = LIFE;

        Bullet(Vec3d pos, Vec3d vel, PlaneEntity plane, float damage) {
            this.pos = pos;
            this.vel = vel;
            this.plane = plane;
            this.damage = damage;
        }
    }

    private static final Map<ServerWorld, List<Bullet>> WORLDS = new IdentityHashMap<>();

    private Bullets() {
    }

    public static void fire(ServerWorld world, Vec3d from, Vec3d vel, PlaneEntity plane, float damage) {
        WORLDS.computeIfAbsent(world, w -> new ArrayList<>()).add(new Bullet(from, vel, plane, damage));
    }

    public static void clear() {
        WORLDS.clear();
    }

    public static void tick(ServerWorld world) {
        List<Bullet> list = WORLDS.get(world);
        if (list == null || list.isEmpty()) return;
        Iterator<Bullet> it = list.iterator();
        while (it.hasNext()) {
            Bullet b = it.next();
            if (--b.life < 0 || !step(world, b)) it.remove();
        }
    }

    /** @return false when the bullet is gone. */
    private static boolean step(ServerWorld world, Bullet b) {
        Vec3d start = b.pos;
        Vec3d end = start.add(b.vel);
        BlockPos sp = BlockPos.ofFloored(start);
        if (!world.isChunkLoaded(sp.getX() >> 4, sp.getZ() >> 4)) return false;
        BlockHitResult block = world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.ANY, b.plane));
        Vec3d stop = block.getType() == HitResult.Type.MISS ? end : block.getPos();
        // entities along the path (planes and missiles are big and fast: a little margin)
        Entity hit = null;
        Vec3d hitPos = null;
        double best = start.squaredDistanceTo(stop);
        Box sweep = new Box(start, stop).expand(4.0);
        for (Entity e : world.getOtherEntities(b.plane, sweep, e -> canHit(e, b.plane))) {
            double m = e instanceof PlaneEntity p ? Math.min(1.6, p.type.halfSpan * 0.35) : e instanceof MissileEntity ? 0.6 : 0.15;
            Box box = e.getBoundingBox().expand(m, m * 0.5, m);
            Optional<Vec3d> at = box.raycast(start, stop);
            if (at.isEmpty() && box.contains(start)) at = Optional.of(start);
            if (at.isPresent()) {
                double d = start.squaredDistanceTo(at.get());
                if (d < best) {
                    best = d;
                    hit = e;
                    hitPos = at.get();
                }
            }
        }
        if (hit != null) {
            hitEntity(world, b, hit, hitPos);
            return false;
        }
        if (block.getType() != HitResult.Type.MISS) {
            hitBlock(world, b, block);
            return false;
        }
        b.pos = end;
        b.vel = b.vel.add(0.0, -GRAVITY, 0.0).multiply(0.995);
        return true;
    }

    private static boolean canHit(Entity e, PlaneEntity shooter) {
        if (!e.isAlive() || e.isSpectator()) return false;
        if (e.getRootVehicle() == shooter) return false;
        return e instanceof LivingEntity || e instanceof PlaneEntity || e instanceof MissileEntity || e instanceof BombEntity
                || e.canHit();
    }

    private static void hitEntity(ServerWorld world, Bullet b, Entity e, Vec3d at) {
        Fx.particles(world, ModParticles.SPARK, at.x, at.y, at.z, 4, 0.15, 0.15, 0.15, 0.12, 160, false);
        if (e instanceof PlaneEntity plane) {
            boolean wasAlive = !plane.dead();
            plane.hurt(world, b.damage, false);
            if (world.getRandom().nextFloat() < 0.5f) {
                Fx.soundAround(world, at, ModSounds.BULLET_HIT, 48, 0.7f, 1.2f + world.getRandom().nextFloat() * 0.3f);
            }
            if (wasAlive && plane.dead() && b.plane.getControllingPassenger() instanceof PlayerEntity shooter) {
                Fx.actionBar(shooter, Text.literal(plane.type.displayName + " shot down!").formatted(Formatting.GOLD));
            }
            return;
        }
        if (e instanceof MissileEntity missile) {
            // a stream of bullets can bring a missile down, it takes many hits
            if (world.getRandom().nextFloat() < 0.06f) missile.intercept(world);
            return;
        }
        if (e instanceof BombEntity) {
            Fx.soundAround(world, at, ModSounds.BULLET_HIT, 32, 0.5f, 1.4f);
            return;
        }
        LivingEntity pilot = b.plane.getControllingPassenger();
        DamageSource src = world.getDamageSources().mobProjectile(b.plane, pilot);
        e.damage(world, src, b.damage * 2.0f);
        e.setVelocity(e.getVelocity().add(b.vel.normalize().multiply(0.08)));
    }

    private static void hitBlock(ServerWorld world, Bullet b, BlockHitResult hit) {
        Vec3d at = hit.getPos();
        BlockPos pos = hit.getBlockPos();
        BlockState state = world.getBlockState(pos);
        if (!state.getFluidState().isEmpty()) {
            Fx.particles(world, ModParticles.SPLASH, at.x, at.y + 0.1, at.z, 1, 0.1, 0.0, 0.1, 0.02, 160, false);
            Fx.particles(world, ParticleTypes.SPLASH, at.x, at.y + 0.1, at.z, 6, 0.2, 0.1, 0.2, 0.1, 96, false);
            return;
        }
        if (state.isAir()) return;
        Fx.particles(world, new BlockStateParticleEffect(ParticleTypes.BLOCK, state), at.x, at.y, at.z, 6, 0.1, 0.1, 0.1, 0.15, 96, false);
        Fx.particles(world, ParticleTypes.SMOKE, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.01, 96, false);
        if (world.getRandom().nextFloat() < 0.35f) {
            Fx.particles(world, ModParticles.SPARK, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.15, 128, false);
        }
        if (world.getRandom().nextFloat() < 0.25f) {
            Fx.soundAround(world, at, ModSounds.BULLET_HIT, 40, 0.45f, 0.9f + world.getRandom().nextFloat() * 0.4f);
        }
        // glass, leaves and other fragile blocks break, if block damage allows it
        if (ServerConfig.fragileDamage() && fragile(state) && state.getHardness(world, pos) >= 0.0f) {
            world.breakBlock(pos, false);
        }
    }

    private static boolean fragile(BlockState s) {
        BlockSoundGroup g = s.getSoundGroup();
        return g == BlockSoundGroup.GLASS || s.isIn(BlockTags.LEAVES) || s.isIn(BlockTags.FLOWERS) || s.isIn(BlockTags.CROPS)
                || s.isIn(BlockTags.REPLACEABLE);
    }

    /** Where the guns converge (the gunsight shows this point). */
    public static double convergence() {
        return 220.0;
    }
}
