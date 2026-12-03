package com.ballisticops.missile;

import com.ballisticops.BallisticOps;
import com.ballisticops.network.EarPayload;
import com.ballisticops.network.ExplosionCloudPayload;
import com.ballisticops.registry.ModBlocks;
import com.ballisticops.registry.ModDamage;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.WaterCreatureEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.LightType;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Runs long effects (crater carving, smoke, fire, delayed sounds) spread over many server ticks. */
public final class ImpactManager {
    public interface Job {
        /** @return true when finished. */
        boolean tick(ServerWorld world);
    }

    public enum Mode {
        AIR, UNDERWATER, UNDERGROUND
    }

    private static final Map<RegistryKey<World>, List<Job>> JOBS = new HashMap<>();
    /** Damage of one cluster bomblet at point blank (falls off over 5.5 blocks). */
    public static final float BOMBLET_DAMAGE = 18.5f;

    private ImpactManager() {
    }

    public static void add(ServerWorld world, Job job) {
        JOBS.computeIfAbsent(world.getRegistryKey(), k -> new ArrayList<>()).add(job);
    }

    public static void delay(ServerWorld world, int ticks, Runnable action) {
        add(world, new Job() {
            private int left = ticks;

            @Override
            public boolean tick(ServerWorld w) {
                if (left-- > 0) return false;
                action.run();
                return true;
            }
        });
    }

    public static void tick(ServerWorld world) {
        Wind.tick(world);
        List<Job> jobs = JOBS.get(world.getRegistryKey());
        if (jobs == null || jobs.isEmpty()) return;
        for (Job job : new ArrayList<>(jobs)) {
            boolean done;
            try {
                done = job.tick(world);
            } catch (Exception e) {
                BallisticOps.LOGGER.error("Ballistic Ops effect failed", e);
                done = true;
            }
            if (done) jobs.remove(job);
        }
    }

    public static void clear() {
        JOBS.clear();
        Tracking.clear();
        Wind.clear();
        ReconStore.clear();
    }

    /** MK1 (Scud): fragmentation warhead - steel splinters fly far, hit whoever is in the open and smash glass and leaves. */
    private static void shrapnel(ServerWorld world, Vec3d c0, Random r) {
        Vec3d c = c0.add(0, 1.2, 0);
        double range = 42.0;
        DamageSource src = world.getDamageSources().create(ModDamage.MISSILE_BLAST);
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(range), LivingEntity::isAlive)) {
            Vec3d eye = new Vec3d(e.getX(), e.getEyeY() - 0.4, e.getZ());
            double d = eye.distanceTo(c);
            if (d > range || d < 4.0) continue;
            BlockHitResult h = world.raycast(new RaycastContext(c, eye, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, e));
            if (h.getType() == HitResult.Type.BLOCK) continue;   // behind cover: safe
            float dmg = (float) (22.0 * Math.pow(1.0 - d / range, 0.8) + 2.0 + r.nextDouble() * 3.0);
            e.timeUntilRegen = 0;
            e.damage(world, src, dmg);
        }
        for (int i = 0; i < 150; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double y = r.nextDouble() * 0.55 - 0.1;
            double h = Math.sqrt(1 - y * y);
            double sp = 1.4 + r.nextDouble() * 1.6;
            Fx.particles(world, ModParticles.SPARK, c.x, c.y, c.z, 0, Math.cos(a) * h * sp, y * sp, Math.sin(a) * h * sp, 1.0, 400, true);
        }
        for (ServerPlayerEntity p : world.getPlayers()) {
            double d = Math.sqrt(p.squaredDistanceTo(c));
            if (d < 90) delay(world, (int) (d / 17.0), () -> Fx.soundFrom(p, ModSounds.SHRAPNEL, c, (float) MathHelper.clamp(1.1 - d / 90, 0.3, 1.0), 1.0f));
        }
        if (!com.ballisticops.ServerConfig.fragileDamage()) return;
        for (int i = 0; i < 700; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double y = r.nextDouble() * 0.9 - 0.3;
            double h = Math.sqrt(1 - y * y);
            Vec3d d = new Vec3d(Math.cos(a) * h, y, Math.sin(a) * h);
            for (double t = 1.5; t < 32.0; t += 0.5) {
                BlockPos p = BlockPos.ofFloored(c.add(d.multiply(t)));
                BlockState s = world.getBlockState(p);
                if (s.isAir()) continue;
                boolean fragile = s.isIn(net.minecraft.registry.tag.BlockTags.LEAVES) || s.getBlock() instanceof net.minecraft.block.TransparentBlock
                        || (s.getBlock() instanceof net.minecraft.block.PaneBlock && !s.isOf(Blocks.IRON_BARS));
                if (fragile) {
                    world.breakBlock(p, false);
                    if (r.nextFloat() < 0.4f) break;
                    continue;
                }
                if (!s.getCollisionShape(world, p).isEmpty()) break;
            }
        }
    }

    private static BlockPos firstAir(ServerWorld world, BlockPos p) {
        BlockPos.Mutable m = p.mutableCopy();
        for (int i = 0; i < 12 && !world.getBlockState(m).isAir(); i++) m.move(0, 1, 0);
        return m.toImmutable();
    }

    static boolean isWater(World world, BlockPos p) {
        return world.getFluidState(p).isIn(FluidTags.WATER);
    }

    // =================================================================== main detonation

    public static void detonate(ServerWorld world, BlockPos impact, MissileTier tier, Vec3d vent, BlockPos pad) {
        detonate(world, impact, tier, vent, pad, 0.0);
    }

    /** @param impactSpeed speed of the missile when it hit (blocks/tick): fast hits get a much louder supersonic slam. */
    public static void detonate(ServerWorld world, BlockPos impact, MissileTier tier, Vec3d vent, BlockPos pad, double impactSpeed) {
        if (tier.kind == MissileTier.Kind.THERMOBARIC && !isWater(world, impact)) {
            // Fuel-air explosive: a first small charge spreads a cloud of fuel, which then ignites as a whole.
            BlockPos at = impact.toImmutable();
            fuelCloud(world, Vec3d.ofCenter(at).add(0, 1.0, 0), tier);
            delay(world, 16, () -> detonateNow(world, at, tier, vent, pad, 0.0));
            return;
        }
        detonateNow(world, impact, tier, vent, pad, impactSpeed);
    }

    /** Thermobaric first stage: the burster charge throws a wide, low cloud of fuel mist. */
    private static void fuelCloud(ServerWorld world, Vec3d c, MissileTier tier) {
        Random r = world.getRandom();
        Fx.soundAround(world, c, ModSounds.CLUSTER_BURST, 360, 1.0f, 0.65f);
        Fx.particles(world, ParticleTypes.EXPLOSION, c.x, c.y, c.z, 2, 0.5, 0.3, 0.5, 0.0, 400, true);
        int n = 150;
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double sp = 0.25 + r.nextDouble() * (tier.r2 / 22.0);
            Fx.particles(world, ModParticles.SMOKE_LIGHT, c.x, c.y + r.nextDouble() * 1.5, c.z, 0, Math.cos(a) * sp,
                    0.02 + r.nextDouble() * 0.12, Math.sin(a) * sp, 1.0, 400, true);
        }
        Fx.shakeAround(world, c, 60, 0.3f, 10);
    }

    private static void detonateNow(ServerWorld world, BlockPos impact, MissileTier tier, Vec3d vent, BlockPos pad, double impactSpeed) {
        BlockPos center = impact.toImmutable();
        Vec3d c = new Vec3d(center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5);
        Random r = world.getRandom();

        boolean underwater = isWater(world, center) || isWater(world, center.up());
        int waterLevel = Integer.MIN_VALUE;
        int waterDepth = 0;
        if (underwater) {
            BlockPos.Mutable m = center.mutableCopy();
            while (m.getY() < world.getTopYInclusive() && isWater(world, m.up())) m.move(Direction.UP);
            waterLevel = m.getY();
            waterDepth = waterLevel - center.getY();
        }
        int surfaceY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, center.getX(), center.getZ()) - 1;
        boolean underground = !underwater && surfaceY - center.getY() > tier.r1 + 2;
        Mode mode = underwater ? Mode.UNDERWATER : underground ? Mode.UNDERGROUND : Mode.AIR;

        BlockState ground = world.getBlockState(center);
        if (ground.isAir() || !ground.getFluidState().isEmpty()) ground = Blocks.DIRT.getDefaultState();
        double range = 760;
        double s = tier.r1;

        if (mode == Mode.AIR) {
            // 0.5 patch: the smoke cloud (and the mushroom of the big ones) is grown by each client from one packet,
            // thick enough to swallow the fireball like a real blast.
            ExplosionCloudPayload cloud = new ExplosionCloudPayload(c.x, c.y, c.z, tier.ordinal(), r.nextLong());
            for (ServerPlayerEntity viewer : world.getPlayers()) {
                if (viewer.squaredDistanceTo(c) < 1600.0 * 1600.0) ServerPlayNetworking.send(viewer, cloud);
            }
            // Blinding fireball: yellow-white, it swells and rises, cools to orange and turns into smoke.
            // Kept smaller than before: it burns inside the smoke cloud and is mostly hidden by it.
            int balls = Math.min(80, 16 + tier.r1 * 2);
            for (int i = 0; i < balls; i++) {
                Vec3d v = randomDir(r, 0.25).multiply(0.08 + r.nextDouble() * (0.15 + s / 45.0));
                double off = r.nextDouble() * s * 0.25;
                Vec3d o = randomDir(r, 0.0).multiply(off);
                Fx.particles(world, ModParticles.FIREBALL, c.x + o.x, c.y + 1.5 + Math.abs(o.y), c.z + o.z, 0, v.x, v.y * 0.6 + 0.12, v.z, 1.0, range, true);
            }
            int fire = Math.min(60, 12 + tier.r1);
            for (int i = 0; i < fire; i++) {
                Vec3d v = randomDir(r, 0.2).multiply(0.3 + r.nextDouble() * (0.3 + s / 40.0));
                Fx.particles(world, ModParticles.FLAME_BIG, c.x, c.y + 1, c.z, 0, v.x, v.y + 0.15, v.z, 1.0, range, true);
            }
            // Burning fragments flung high, each drawing a thin bright trail as it falls back.
            int streaks = Math.min(70, 14 + tier.r1 * 2);
            for (int i = 0; i < streaks; i++) {
                Vec3d v = randomDir(r, 0.35).multiply(0.5 + r.nextDouble() * (0.7 + s / 30.0));
                Fx.particles(world, ModParticles.STREAK, c.x, c.y + 1.5, c.z, 0, v.x, Math.abs(v.y) + 0.35, v.z, 1.0, range, true);
            }
            int dust = Math.min(140, 40 + tier.r1);
            for (int i = 0; i < dust; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                double sp = 0.6 + r.nextDouble() * (0.8 + s / 25.0);
                Fx.particles(world, ModParticles.DUST_CLOUD, c.x, c.y + 0.5, c.z, 0, Math.cos(a) * sp, 0.05 + r.nextDouble() * 0.1,
                        Math.sin(a) * sp, 1.0, range, true);
            }
            // Glowing shrapnel arcing out of the fireball.
            int sparks = Math.min(220, 60 + tier.r1 * 3);
            for (int i = 0; i < sparks; i++) {
                Vec3d v = randomDir(r, 0.15).multiply(0.5 + r.nextDouble() * (0.6 + s / 45.0));
                Fx.particles(world, ModParticles.SPARK, c.x, c.y + 1, c.z, 0, v.x, v.y + 0.2, v.z, 1.0, 400, true);
            }
            Fx.particles(world, new BlockStateParticleEffect(ParticleTypes.DUST_PILLAR, ground), c.x, c.y + 0.5, c.z, 400, s * 0.6, 0.6, s * 0.6, 0.4, range, true);
            Fx.particles(world, new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), c.x, c.y + 1, c.z, 300, s * 0.45, 2.0, s * 0.45, 0.8, range, true);
            Fx.particles(world, ParticleTypes.LAVA, c.x, c.y + 1, c.z, 60, s * 0.3, 1.0, s * 0.3, 0, range, true);
            if (tier.kind == MissileTier.Kind.THERMOBARIC) {
                // The whole fuel cloud burns at once: a wide, low wall of fire instead of a single fireball.
                for (int i = 0; i < 260; i++) {
                    double a = r.nextDouble() * Math.PI * 2;
                    double d = Math.sqrt(r.nextDouble()) * tier.r2 * 0.75;
                    Fx.particles(world, ModParticles.FLAME_BIG, c.x + Math.cos(a) * d, c.y + 0.5 + r.nextDouble() * 3.0, c.z + Math.sin(a) * d,
                            0, r.nextGaussian() * 0.05, 0.08 + r.nextDouble() * 0.2, r.nextGaussian() * 0.05, 1.0, range, true);
                }
            }
            if (com.ballisticops.ServerConfig.blockDamage()) spawnDebris(world, center, tier, r);
            // The fireball lights up everything around it for a moment (very visible at night).
            int hold = 14 + tier.r1;
            int fade = 50 + tier.r1 * 3;
            com.ballisticops.util.TempLights.set(world, firstAir(world, center.up(2)), 15, hold, fade);
            if (tier.r1 >= 8) {
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2 + r.nextDouble() * 0.5;
                    BlockPos p = BlockPos.ofFloored(c.x + Math.cos(a) * tier.r1 * 0.7, c.y + 2, c.z + Math.sin(a) * tier.r1 * 0.7);
                    com.ballisticops.util.TempLights.set(world, firstAir(world, p), 15, hold / 2, fade);
                }
            }
        } else if (mode == Mode.UNDERWATER) {
            double top = waterLevel + 1.0;
            for (int i = 0; i < 140; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                double out = r.nextDouble() * 0.5;
                Fx.particles(world, ModParticles.SPLASH, c.x + Math.cos(a) * s * 0.15, top, c.z + Math.sin(a) * s * 0.15, 0,
                        Math.cos(a) * out, 0.8 + r.nextDouble() * 1.4, Math.sin(a) * out, 1.0, range, true);
            }
            Fx.particles(world, ParticleTypes.SPLASH, c.x, top, c.z, 400, s * 0.4, 0.5, s * 0.4, 0.5, range, true);
            Fx.particles(world, ParticleTypes.BUBBLE, c.x, c.y, c.z, 300, s * 0.4, s * 0.3, s * 0.4, 0.3, range, true);
            Fx.particles(world, ParticleTypes.BUBBLE_COLUMN_UP, c.x, c.y, c.z, 200, s * 0.3, s * 0.3, s * 0.3, 0.2, range, true);
            Fx.particles(world, ModParticles.SMOKE_LIGHT, c.x, top + 1, c.z, 40, s * 0.3, 1.0, s * 0.3, 0.1, range, true);
            deadFish(world, c, top, tier, waterDepth, r);
        } else {
            Vec3d v = vent != null ? vent : new Vec3d(c.x, surfaceY + 1.0, c.z);
            BlockState surf = world.getBlockState(BlockPos.ofFloored(v.x, surfaceY, v.z));
            if (surf.isAir()) surf = ground;
            Fx.particles(world, new BlockStateParticleEffect(ParticleTypes.BLOCK, surf), v.x, v.y + 0.5, v.z, 300, 2.0, 1.5, 2.0, 1.0, range, true);
            Fx.particles(world, ModParticles.DUST_CLOUD, v.x, v.y + 1, v.z, 40, 3.0, 1.0, 3.0, 0.2, range, true);
            Fx.particles(world, ModParticles.SMOKE_DARK, v.x, v.y + 1, v.z, 25, 1.0, 1.5, 1.0, 0.1, range, true);
        }

        damageEntities(world, c, tier, mode);
        playerEffects(world, c, tier, mode, impactSpeed);
        // 0.5: what makes each warhead different
        if (tier == MissileTier.STRIKER && mode == Mode.AIR) shrapnel(world, c, r);
        if (tier == MissileTier.ICBM) Emp.pulse(world, c, 160.0, 20 * 60);
        scatterMobs(world, c, Math.max(32.0, tier.r3 * 1.6));
        boolean blocks = com.ballisticops.ServerConfig.blockDamage();
        if (blocks) add(world, new CraterJob(world, center, tier, waterLevel, underground, pad, com.ballisticops.ServerConfig.craterScale()));
        Vec3d smokeOrigin = mode == Mode.UNDERGROUND ? (vent != null ? vent : new Vec3d(c.x, surfaceY + 1.0, c.z)) : c;
        add(world, new SmokeJob(world, smokeOrigin, tier, mode, waterLevel));
        add(world, new ShockwaveJob(world, mode == Mode.UNDERGROUND ? smokeOrigin : c, tier, mode, waterLevel));
        double glass = mode == Mode.UNDERGROUND ? tier.r2 : Math.min(160.0, Math.max(tier.r3 * 1.5, 12.0));
        if (com.ballisticops.ServerConfig.fragileDamage()) add(world, new GlassJob(world, c, glass));
        if (com.ballisticops.ServerConfig.fires() && tier.kind == MissileTier.Kind.NAPALM && mode != Mode.UNDERWATER) add(world, new NapalmJob(world, center, tier));
        BallisticOps.LOGGER.info("{} detonated at {} ({})", tier.displayName, center.toShortString(), mode);
    }

    private static Vec3d randomDir(Random r, double minUp) {
        double a = r.nextDouble() * Math.PI * 2;
        double y = minUp + r.nextDouble() * (1.0 - minUp);
        double h = Math.sqrt(Math.max(0.0, 1 - y * y));
        return new Vec3d(Math.cos(a) * h, y, Math.sin(a) * h);
    }

    /** Animals and villagers near a blast run away from it. */
    static void scatterMobs(ServerWorld world, Vec3d c, double radius) {
        Box box = new Box(c.x - radius, c.y - 24, c.z - radius, c.x + radius, c.y + 24, c.z + radius);
        for (net.minecraft.entity.mob.MobEntity mob : world.getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class, box,
                m -> m.isAlive() && !(m instanceof net.minecraft.entity.mob.HostileEntity))) {
            Vec3d away = new Vec3d(mob.getX() - c.x, 0, mob.getZ() - c.z);
            if (away.lengthSquared() < 1.0E-3) away = new Vec3d(1, 0, 0);
            Vec3d to = new Vec3d(mob.getX(), mob.getY(), mob.getZ()).add(away.normalize().multiply(20.0));
            mob.getNavigation().startMovingTo(to.x, to.y, to.z, 1.6);
        }
    }

    /** Real chunks of ground flung out of the crater. */
    private static void spawnDebris(ServerWorld world, BlockPos center, MissileTier tier, Random r) {
        for (int i = 0; i < tier.debris; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double dist = r.nextDouble() * tier.r1 * 0.7;
            int x = MathHelper.floor(center.getX() + 0.5 + Math.cos(ang) * dist);
            int z = MathHelper.floor(center.getZ() + 0.5 + Math.sin(ang) * dist);
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1 - r.nextInt(2);
            if (Math.abs(y - center.getY()) > tier.r1) continue;
            BlockPos p = new BlockPos(x, y, z);
            BlockState st = world.getBlockState(p);
            if (st.isAir() || !st.getFluidState().isEmpty() || st.hasBlockEntity() || st.getHardness(world, p) < 0) continue;
            // Scorched and broken chunks look more like real debris than clean grass blocks.
            if (st.isOf(Blocks.GRASS_BLOCK) || st.isOf(Blocks.PODZOL) || st.isOf(Blocks.MYCELIUM)) {
                st = r.nextBoolean() ? Blocks.COARSE_DIRT.getDefaultState() : ModBlocks.SCORCHED_DIRT.getDefaultState();
            } else if (CraterJob.isStoneLike(st) && r.nextFloat() < 0.5f) {
                st = r.nextBoolean() ? Blocks.COBBLESTONE.getDefaultState() : ModBlocks.SCORCHED_STONE.getDefaultState();
            }
            FallingBlockEntity block = FallingBlockEntity.spawnFromBlock(world, p, st);
            double sp = 0.4 + r.nextDouble() * (0.5 + tier.r1 / 60.0);
            block.setVelocity(Math.cos(ang) * sp, 0.7 + r.nextDouble() * (0.7 + tier.r1 / 50.0), Math.sin(ang) * sp);
        }
    }

    private static void deadFish(ServerWorld world, Vec3d c, double top, MissileTier tier, int depth, Random r) {
        if (depth < 3) return;
        int n = 2 + r.nextInt(3 + tier.r1 / 8);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double d = r.nextDouble() * Math.max(4.0, tier.r1 * 0.8);
            ItemStack fish = new ItemStack(r.nextFloat() < 0.6f ? Items.COD : Items.SALMON);
            ItemEntity item = new ItemEntity(world, c.x + Math.cos(a) * d, top - 1.5, c.z + Math.sin(a) * d, fish);
            item.setVelocity(0, 0.05, 0);
            world.spawnEntity(item);
        }
    }

    /**
     * How exposed something is to the blast: 1 = in the open, lower behind walls.
     * Strong blast-resistant blocks (reinforced concrete, blast doors, obsidian...) shield much better.
     */
    static double cover(ServerWorld world, Vec3d blast, Vec3d target, Entity entity) {
        double dist = blast.distanceTo(target);
        if (dist < 1.5 || dist > 180.0) return 1.0;
        BlockHitResult hit = world.raycast(new RaycastContext(blast, target, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, entity));
        if (hit.getType() != HitResult.Type.BLOCK) return 1.0;
        if (hit.getPos().distanceTo(target) < 0.6) return 1.0;
        BlockState s = world.getBlockState(hit.getBlockPos());
        float res = s.getBlock().getBlastResistance();
        if (res >= 15f || s.isOf(ModBlocks.REINFORCED_CONCRETE) || s.isOf(ModBlocks.BLAST_DOOR)) return 0.12;
        return 0.45;
    }

    private static void damageEntities(ServerWorld world, Vec3d c, MissileTier tier, Mode mode) {
        double radius = tier.r2 * 1.15;
        boolean thermo = tier.kind == MissileTier.Kind.THERMOBARIC;
        // Thermobaric blasts are worse in confined spaces (caves, bunkers), not better.
        double mult = mode == Mode.UNDERGROUND ? (thermo ? 1.35 : 0.6) : mode == Mode.UNDERWATER ? (thermo ? 0.5 : 0.8) : 1.0;
        double fishRadius = mode == Mode.UNDERWATER ? tier.r2 * 1.8 : radius;
        double scan = Math.max(radius, fishRadius);
        Box box = new Box(c.x - scan, c.y - scan, c.z - scan, c.x + scan, c.y + scan, c.z + scan);
        DamageSource source = world.getDamageSources().create(ModDamage.MISSILE_BLAST);
        Vec3d blast = c.add(0, 1.6, 0);
        List<Entity> list = world.getOtherEntities(null, box, ent -> ent.isAlive() && !(ent instanceof FallingBlockEntity));
        for (Entity e : list) {
            double d = Math.sqrt(e.squaredDistanceTo(c.x, c.y, c.z));
            boolean fish = e instanceof WaterCreatureEntity && e.isTouchingWater();
            double rad = fish ? fishRadius : radius;
            if (d > rad) continue;
            double f = 1.0 - d / rad;
            if (e instanceof ItemEntity && d < tier.r1) {
                e.discard();
                continue;
            }
            double k = 1.0;
            if (mode != Mode.UNDERWATER && d > tier.r1 * 0.5) {
                Vec3d eye = new Vec3d(e.getX(), e.getEyeY(), e.getZ());
                k = Math.max(cover(world, blast, eye, e), cover(world, blast, new Vec3d(e.getX(), e.getY() + 0.3, e.getZ()), e));
                // The pressure wave of a fuel-air blast flows around walls and into openings.
                if (thermo) k = Math.max(k, 0.8);
            }
            if (e instanceof LivingEntity) {
                float dmg = (float) (tier.maxDamage * mult * Math.pow(f, 1.6) * k);
                if (fish) dmg = Math.max(dmg, 30.0f * (float) f);
                e.damage(world, source, dmg);
                if (mode == Mode.AIR && d < tier.r1 * 1.3 && k > 0.5) e.setOnFireFor(6.0f);
                if (thermo && mode != Mode.UNDERWATER && d < tier.r2) e.setOnFireFor(8.0f);
            }
            double hx = e.getX() - c.x;
            double hz = e.getZ() - c.z;
            double hl = Math.sqrt(hx * hx + hz * hz);
            if (hl < 1.0E-3) {
                hx = 0;
                hz = 0;
                hl = 1;
            }
            double push = (0.6 + tier.r1 / 25.0) * f * mult * k;
            e.addVelocity(hx / hl * push * 2.0, 0.35 * k + push, hz / hl * push * 2.0);
        }
    }

    // =================================================================== what each player sees, hears and feels

    private static boolean enclosed(ServerWorld world, ServerPlayerEntity p) {
        BlockPos eye = BlockPos.ofFloored(p.getX(), p.getEyeY(), p.getZ());
        return !world.isSkyVisible(eye) && world.getLightLevel(LightType.SKY, eye) <= 10;
    }

    /** True when there are big slopes/mountains around the listener that would echo the blast back. */
    private static boolean mountainsAround(ServerWorld world, ServerPlayerEntity p) {
        int count = 0;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            for (int d : new int[]{40, 80}) {
                int x = MathHelper.floor(p.getX() + Math.cos(a) * d);
                int z = MathHelper.floor(p.getZ() + Math.sin(a) * d);
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                if (world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) > p.getY() + 15) count++;
            }
        }
        return count >= 4;
    }

    /**
     * Light arrives instantly (flash), sound travels at ~343 m/s (17 blocks per tick):
     * far away players see the blast first and hear/feel it a moment later.
     * Walls and bunkers block most of the flash, the ringing and the shaking.
     */
    private static void playerEffects(ServerWorld world, Vec3d c, MissileTier tier, Mode mode, double impactSpeed) {
        // 0 at ~1.5 b/t, 1 at 6 b/t and above (the supersonic missile)
        float slam = (float) MathHelper.clamp((impactSpeed - 1.5) / 4.5, 0.0, 1.0);
        // 0.5 patch (in the spirit of Explosion Overhaul): full loudness out to ~500 blocks, then it fades slowly and a
        // big blast can still be heard 2500-3000 blocks away. The farther you are, the more the air eats the crack:
        // near -> sharp blast, a few hundred blocks -> boom, ~1000 -> heavy rolling whump, ~2000 -> deep thud.
        double hearing = tier.huge() ? 3200.0 : tier.big() ? 2700.0 : 2200.0;
        double full = tier.huge() ? 700.0 : tier.big() ? 550.0 : 450.0;
        float flashBase = tier.flash * (mode == Mode.AIR ? 1.0f : mode == Mode.UNDERWATER ? 0.25f : 0.1f);
        double shakeMul = mode == Mode.UNDERGROUND ? 1.3 : mode == Mode.UNDERWATER ? 0.7 : 1.0;
        Vec3d fireball = c.add(0, 2.5, 0);
        for (ServerPlayerEntity player : world.getPlayers()) {
            double d = Math.sqrt(player.squaredDistanceTo(c.x, c.y, c.z));
            if (d > hearing) continue;

            Vec3d eye = new Vec3d(player.getX(), player.getEyeY(), player.getZ());
            double shelter;
            if (d < 170) shelter = cover(world, fireball, eye, player);
            else shelter = enclosed(world, player) ? 0.3 : 1.0;
            boolean bunker = shelter < 0.2;

            float fi = (float) (flashBase * Math.pow(MathHelper.clamp(1.0 - d / (tier.r3 * 5.0 + 80.0), 0.0, 1.0), 1.5));
            if (d < tier.r2 * 1.5) fi = Math.max(fi, flashBase);
            fi *= (float) (shelter < 0.5 ? shelter * 0.6 : shelter);
            if (fi > 0.03f) Fx.flash(player, fi, (int) (6 + 40 * fi * fi), (int) (30 + 230 * Math.pow(fi, 1.5)));

            int delay = (int) Math.min(200, d / 17.15); // speed of sound: 343 m/s
            float loud = d <= full ? 1.0f : (float) Math.max(0.07, Math.pow(1.0 - (d - full) / (hearing - full), 1.35));
            float wNear = (float) (1.0 - smoothstep(80.0, 140.0, d));
            float wMid = (float) (smoothstep(60.0, 120.0, d) * (1.0 - smoothstep(520.0, 950.0, d)));
            float wDist = (float) (smoothstep(420.0, 750.0, d) * (1.0 - smoothstep(1400.0, 1950.0, d)));
            float wVeryFar = (float) smoothstep(1300.0, 1850.0, d);
            float shakeRaw = (float) (tier.shake * shakeMul * Math.pow(MathHelper.clamp(1.0 - d / (tier.r3 * 7.0), 0.0, 1.0), 1.3));
            shakeRaw *= 1.0f + 0.35f * slam;
            final float shake = bunker ? shakeRaw * 0.5f : shakeRaw;
            int shakeTicks = (int) (25 + 70 * Math.min(1.0, shake));
            boolean near = d < 100;
            boolean big = tier.big();
            delay(world, delay, () -> {
                if (player.isRemoved()) return;
                boolean submerged = player.isSubmergedInWater();
                boolean inside = !submerged && (bunker || enclosed(world, player));
                // 0.6: no artificial echo when Sound Physics is installed (it makes the real reflections); without it the
                // echo is a soft, deep roll instead of a second bang (it sounded like a double explosion in cities)
                boolean echo = !SOUND_PHYSICS && !submerged && !inside && d < 1200.0 && mountainsAround(world, player);
                if (mode == Mode.UNDERWATER) {
                    Fx.soundFrom(player, ModSounds.UNDERWATER_BOOM, c, loud, 1.0f);
                    if (near && !submerged) Fx.soundFrom(player, ModSounds.EXPLOSION_MUFFLED, c, loud * 0.7f, 0.9f);
                } else if (submerged) {
                    Fx.soundFrom(player, ModSounds.UNDERWATER_BOOM, c, loud * 0.9f, 0.8f);
                    Fx.soundFrom(player, ModSounds.EXPLOSION_MUFFLED, c, loud * 0.6f, 0.7f);
                } else if (mode == Mode.UNDERGROUND || inside) {
                    if (d > 900.0) Fx.soundFrom(player, ModSounds.EXPLOSION_VERY_FAR, c, Math.min(1.0f, loud * 1.1f), 0.9f);
                    else Fx.soundFrom(player, ModSounds.EXPLOSION_MUFFLED, c, loud, mode == Mode.UNDERGROUND ? 0.75f : 0.9f);
                    if (mode == Mode.UNDERGROUND) Fx.soundFrom(player, ModSounds.UNDERWATER_BOOM, c, loud * 0.7f, 0.7f);
                } else {
                    // open air: layers cross-fade with distance
                    if (wNear > 0.02f) {
                        Fx.soundFrom(player, tier.huge() ? ModSounds.EXPLOSION_HUGE : ModSounds.EXPLOSION_NEAR, c, loud * wNear,
                                0.95f + player.getRandom().nextFloat() * 0.1f);
                        Fx.soundFrom(player, SoundEvents.ENTITY_GENERIC_EXPLODE, c, loud * 0.7f * wNear, 0.55f);
                    }
                    if (wMid > 0.02f) {
                        Fx.soundFrom(player, ModSounds.EXPLOSION_FAR, c, loud * wMid, tier.huge() ? 0.8f : 1.0f);
                        Fx.soundFrom(player, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, c, loud * 0.5f * wMid, 0.5f);
                    }
                    if (wDist > 0.02f) {
                        Fx.soundFrom(player, ModSounds.EXPLOSION_DISTANT, c, Math.min(1.0f, loud * 1.1f * wDist),
                                (tier.huge() ? 0.85f : tier.big() ? 0.93f : 1.0f) * (0.96f + player.getRandom().nextFloat() * 0.08f));
                    }
                    if (wVeryFar > 0.02f) {
                        Fx.soundFrom(player, ModSounds.EXPLOSION_VERY_FAR, c, Math.min(1.0f, loud * 1.25f * wVeryFar),
                                (tier.huge() ? 0.85f : 1.0f) * (0.95f + player.getRandom().nextFloat() * 0.1f));
                    }
                }
                if (impactSpeed > 1.5 && mode != Mode.UNDERWATER && !submerged) {
                    // Very loud crash of a missile hitting faster than sound, louder the faster it was going.
                    float slamVol = loud * (0.45f + 0.55f * slam) * (inside || mode == Mode.UNDERGROUND ? 0.55f : 1.0f);
                    float slamPitch = (inside || mode == Mode.UNDERGROUND ? 0.8f : 1.0f) * (0.92f + player.getRandom().nextFloat() * 0.12f);
                    Fx.soundFrom(player, ModSounds.HYPER_IMPACT, c, Math.min(1.0f, slamVol * 1.15f), slamPitch);
                    if (near && slam > 0.5f) Fx.soundFrom(player, ModSounds.SONIC_CRACK, c, loud, 0.8f);
                }
                Fx.shake(player, shake, shakeTicks);
                if (echo) {
                    int e1 = 12 + player.getRandom().nextInt(8);
                    int e2 = e1 + 14 + player.getRandom().nextInt(10);
                    delay(world, e1, () -> echoTap(player, c, loud * 0.28f, 0.95f));
                    delay(world, e2, () -> echoTap(player, c, loud * 0.14f, 0.85f));
                }
            });
            // Long low rumble rolling across the land after the boom.
            if (mode != Mode.UNDERWATER && (big || d < tier.r3 * 3)) {
                delay(world, delay + 8, () -> {
                    if (!player.isRemoved()) Fx.soundFrom(player, ModSounds.AFTERSHOCK, c, loud * (big ? 0.8f : 0.5f), big ? 0.85f : 1.0f);
                });
            }
            if (d < tier.r3 * 1.2 && mode != Mode.UNDERWATER) {
                delay(world, delay + 22, () -> {
                    if (!player.isRemoved()) Fx.soundFrom(player, ModSounds.DEBRIS, c, loud * 0.8f, 1.0f);
                });
            }
            // Damaged structures creaking and settling.
            if (d < tier.r2 * 1.8 && mode == Mode.AIR) {
                Random pr = player.getRandom();
                for (int i = 0; i < 2; i++) {
                    int when = delay + 40 + pr.nextInt(60) + i * 30;
                    float vol = loud * 0.6f;
                    delay(world, when, () -> {
                        if (!player.isRemoved()) Fx.soundFrom(player, ModSounds.CREAK, c, vol, 0.85f + player.getRandom().nextFloat() * 0.3f);
                    });
                }
            }
            // Muffled hearing + ringing for people close to the blast and not sheltered.
            float ears = (float) MathHelper.clamp((1.0 - d / (tier.r2 * 2.4 + 20.0)) * 1.25, 0.0, 1.0);
            if (mode != Mode.AIR) ears *= 0.6f;
            ears *= (float) (bunker ? 0.25 : shelter < 0.5 ? 0.6 : 1.0);
            if (ears > 0.12f) {
                float strength = ears;
                int ticks = (int) (80 + 260 * ears);
                delay(world, delay, () -> {
                    if (!player.isRemoved()) ServerPlayNetworking.send(player, new EarPayload(strength, ticks));
                });
            }
            if (d < tier.r2 * 1.2 && !bunker) player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 1));
        }
    }

    private static double smoothstep(double a, double b, double x) {
        double t = MathHelper.clamp((x - a) / (b - a), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static final boolean SOUND_PHYSICS = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("sound_physics_remastered");

    private static void echoTap(ServerPlayerEntity player, Vec3d c, float volume, float pitch) {
        if (player.isRemoved()) return;
        // The echo comes back from a slightly different direction than the blast.
        Vec3d head = new Vec3d(player.getX(), player.getEyeY(), player.getZ());
        Vec3d away = head.add(head.subtract(c).normalize().multiply(40)).add(player.getRandom().nextGaussian() * 20, 0,
                player.getRandom().nextGaussian() * 20);
        RegistryEntry<SoundEvent> s = ModSounds.EXPLOSION_VERY_FAR;
        Fx.soundFrom(player, s, away, volume, pitch);
    }

    // =================================================================== smaller events

    /** Missile entering the water: big splash thrown forward along the flight direction. */
    public static void splash(ServerWorld world, Vec3d at, Vec3d dir, MissileTier tier) {
        Random r = world.getRandom();
        int n = 50 + tier.segments * 12;
        double hx = dir.x;
        double hz = dir.z;
        for (int i = 0; i < n; i++) {
            double sp = 0.5 + r.nextDouble() * 0.9;
            Vec3d v = new Vec3d(hx * 0.7 + r.nextGaussian() * 0.3, 0.6 + r.nextDouble() * 0.9, hz * 0.7 + r.nextGaussian() * 0.3).multiply(sp);
            Fx.particles(world, ModParticles.SPLASH, at.x, at.y + 0.5, at.z, 0, v.x, v.y, v.z, 1.0, 320, true);
        }
        for (int i = 0; i < 30; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            Fx.particles(world, ModParticles.SPLASH, at.x, at.y + 0.3, at.z, 0, Math.cos(a) * 0.6, 0.25 + r.nextDouble() * 0.3,
                    Math.sin(a) * 0.6, 1.0, 320, true);
        }
        Fx.particles(world, ParticleTypes.SPLASH, at.x, at.y + 0.5, at.z, 200, 1.5, 0.3, 1.5, 0.6, 256, true);
        Fx.particles(world, ParticleTypes.BUBBLE, at.x, at.y - 1, at.z, 80, 1.0, 1.0, 1.0, 0.2, 256, true);
        Fx.particles(world, ModParticles.SMOKE_LIGHT, at.x, at.y + 1, at.z, 10, 1.0, 0.5, 1.0, 0.05, 256, true);
        Fx.soundAround(world, at, ModSounds.SPLASH_BIG, 200, 1.0f, tier.segments > 4 ? 0.8f : 1.0f);
    }

    public static void smallSplash(ServerWorld world, Vec3d at) {
        Fx.particles(world, ModParticles.SPLASH, at.x, at.y + 0.5, at.z, 24, 0.8, 0.3, 0.8, 0.6, 256, true);
        Fx.particles(world, ParticleTypes.SPLASH, at.x, at.y + 0.5, at.z, 60, 1.0, 0.3, 1.0, 0.5, 192, false);
    }

    public static void clusterBurst(ServerWorld world, Vec3d p) {
        Fx.particles(world, ParticleTypes.EXPLOSION, p.x, p.y, p.z, 4, 0.8, 0.8, 0.8, 0.0, 400, true);
        Fx.particles(world, ModParticles.SMOKE_LIGHT, p.x, p.y, p.z, 14, 1.0, 1.0, 1.0, 0.08, 400, true);
        Fx.particles(world, ModParticles.FLAME_BIG, p.x, p.y, p.z, 10, 0.6, 0.6, 0.6, 0.08, 400, true);
        Fx.soundAround(world, p, ModSounds.CLUSTER_BURST, 320, 1.0f, 1.0f);
        for (ServerPlayerEntity player : world.getPlayers()) {
            double d = Math.sqrt(player.squaredDistanceTo(p));
            if (d < 120) Fx.flash(player, (float) (0.15 * (1 - d / 120)), 2, 20);
        }
    }

    /** One bomblet going off: deadly to people, light damage to the ground. */
    public static void bomblet(ServerWorld world, Vec3d p) {
        Random r = world.getRandom();
        BlockPos bp = BlockPos.ofFloored(p);
        boolean wet = isWater(world, bp);
        Fx.particles(world, ParticleTypes.EXPLOSION, p.x, p.y + 0.3, p.z, 2, 0.4, 0.3, 0.4, 0.0, 256, true);
        if (wet) {
            Fx.particles(world, ModParticles.SPLASH, p.x, p.y + 0.5, p.z, 18, 0.5, 0.3, 0.5, 0.5, 256, true);
        } else {
            for (int i = 0; i < 6; i++) {
                Vec3d v = randomDir(r, 0.2).multiply(0.25);
                Fx.particles(world, ModParticles.FLAME_BIG, p.x, p.y + 0.3, p.z, 0, v.x, v.y, v.z, 1.0, 256, true);
            }
            for (int i = 0; i < 8; i++) {
                Vec3d v = randomDir(r, 0.2).multiply(0.35 + r.nextDouble() * 0.3);
                Fx.particles(world, ModParticles.SPARK, p.x, p.y + 0.3, p.z, 0, v.x, v.y, v.z, 1.0, 160, false);
            }
            Fx.particles(world, ModParticles.DUST_CLOUD, p.x, p.y + 0.3, p.z, 5, 0.8, 0.2, 0.8, 0.1, 256, true);
            Fx.particles(world, ModParticles.SMOKE_DARK, p.x, p.y + 0.8, p.z, 3, 0.4, 0.4, 0.4, 0.03, 256, true);
        }
        Fx.soundAround(world, p, ModSounds.BOMBLET, 192, 1.0f, 0.85f + r.nextFloat() * 0.3f);

        double radius = 5.5;
        DamageSource source = world.getDamageSources().create(ModDamage.MISSILE_BLAST);
        Vec3d blast = p.add(0, 0.6, 0);
        for (Entity e : world.getOtherEntities(null, new Box(p, p).expand(radius), Entity::isAlive)) {
            double d = Math.sqrt(e.squaredDistanceTo(p));
            if (d > radius) continue;
            double f = 1.0 - d / radius;
            double k = cover(world, blast, new Vec3d(e.getX(), e.getEyeY(), e.getZ()), e);
            if (e instanceof LivingEntity) {
                // Every bomblet is its own blast: don't let the hurt cooldown swallow the next ones.
                // Tuned so someone in full (unenchanted) diamond armour in the middle of the strike is left
                // with about 3 hearts; without armour it is deadly.
                e.timeUntilRegen = 0;
                e.damage(world, source, (float) (BOMBLET_DAMAGE * Math.pow(f, 1.2) * k));
                if (d < 2.0 && !wet) e.setOnFireFor(2.0f);
            }
            double hx = e.getX() - p.x;
            double hz = e.getZ() - p.z;
            double hl = Math.max(0.3, Math.sqrt(hx * hx + hz * hz));
            e.addVelocity(hx / hl * 0.5 * f * k, 0.25 * f * k, hz / hl * 0.5 * f * k);
        }
        if (!wet && com.ballisticops.ServerConfig.blockDamage()) {
            for (BlockPos q : BlockPos.iterate(bp.add(-2, -2, -2), bp.add(2, 2, 2))) {
                if (Vec3d.ofCenter(q).squaredDistanceTo(p) > 2.6 || r.nextFloat() > 0.6f) continue;
                BlockState s = world.getBlockState(q);
                if (s.isAir() || !s.getFluidState().isEmpty() || s.hasBlockEntity()) continue;
                float h = s.getHardness(world, q);
                if (h < 0 || h > 0.8f) continue;
                world.setBlockState(q, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
            }
            BlockPos below = bp.down();
            BlockState bs = world.getBlockState(below);
            if (r.nextFloat() < 0.5f && CraterJob.isSoilLike(bs)) {
                world.setBlockState(below, ModBlocks.HOT_SCORCHED_DIRT.getDefaultState(), Block.NOTIFY_ALL);
            }
            if (r.nextFloat() < 0.06f && !world.hasRain(bp) && world.getBlockState(bp).isAir() && !world.getBlockState(below).isAir()) {
                world.setBlockState(bp, Blocks.FIRE.getDefaultState(), Block.NOTIFY_ALL);
            }
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            double d = Math.sqrt(player.squaredDistanceTo(p));
            if (d < 24) Fx.shake(player, (float) (0.3 * (1 - d / 24)), 12);
            if (d < 16 && !wet) Fx.flash(player, (float) (0.12 * (1 - d / 16)), 1, 10);
            if (d < 6 && !wet) ServerPlayNetworking.send(player, new EarPayload((float) (0.35 * (1 - d / 6)), 60));
        }
    }

    public static void interceptBlast(ServerWorld world, Vec3d p) {
        Random r = world.getRandom();
        Fx.particles(world, ParticleTypes.EXPLOSION, p.x, p.y, p.z, 3, 0.6, 0.6, 0.6, 0.0, 512, true);
        for (int i = 0; i < 20; i++) {
            Vec3d v = randomDir(r, -1.0).multiply(0.3);
            Fx.particles(world, ModParticles.FLAME_BIG, p.x, p.y, p.z, 0, v.x, v.y, v.z, 1.0, 512, true);
        }
        for (int i = 0; i < 30; i++) {
            Vec3d v = randomDir(r, -1.0).multiply(0.4 + r.nextDouble() * 0.4);
            Fx.particles(world, ModParticles.SPARK, p.x, p.y, p.z, 0, v.x, v.y, v.z, 1.0, 512, true);
        }
        Fx.particles(world, ModParticles.SMOKE_DARK, p.x, p.y, p.z, 12, 1.0, 1.0, 1.0, 0.05, 512, true);
        Fx.soundAround(world, p, ModSounds.INTERCEPT_BOOM, 420, 1.0f, 1.0f);
        for (ServerPlayerEntity player : world.getPlayers()) {
            double d = Math.sqrt(player.squaredDistanceTo(p));
            if (d < 96) Fx.shake(player, (float) (0.35 * (1 - d / 96)), 15);
            if (d < 64) Fx.flash(player, (float) (0.2 * (1 - d / 64)), 2, 15);
        }
    }

    public static void missileDestroyed(ServerWorld world, Vec3d p, MissileTier tier) {
        Random r = world.getRandom();
        Fx.particles(world, ParticleTypes.EXPLOSION_EMITTER, p.x, p.y, p.z, 1, 0.5, 0.5, 0.5, 0.0, 512, true);
        for (int i = 0; i < 30 + tier.segments * 6; i++) {
            Vec3d v = randomDir(r, -1.0).multiply(0.2 + r.nextDouble() * 0.4);
            Fx.particles(world, ModParticles.SMOKE_DARK, p.x, p.y, p.z, 0, v.x, v.y, v.z, 1.0, 512, true);
        }
        for (int i = 0; i < 50; i++) {
            Vec3d v = randomDir(r, -1.0).multiply(0.3 + r.nextDouble() * 0.6);
            Fx.particles(world, ModParticles.SPARK, p.x, p.y, p.z, 0, v.x, v.y, v.z, 1.0, 512, true);
        }
        Fx.particles(world, ParticleTypes.LAVA, p.x, p.y, p.z, 40, 1.0, 1.0, 1.0, 0.0, 512, true);
        Fx.soundAround(world, p, ModSounds.EXPLOSION_FAR, 600, 1.0f, 1.2f);
    }

    public static void interceptFizzle(ServerWorld world, Vec3d p) {
        Fx.particles(world, ParticleTypes.EXPLOSION, p.x, p.y, p.z, 1, 0.2, 0.2, 0.2, 0.0, 256, true);
        Fx.particles(world, ModParticles.SMOKE_LIGHT, p.x, p.y, p.z, 4, 0.4, 0.4, 0.4, 0.03, 256, true);
        Fx.soundAround(world, p, SoundEvents.ENTITY_GENERIC_EXPLODE, 160, 0.6f, 1.6f);
    }
}
