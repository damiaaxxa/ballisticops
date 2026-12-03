package com.ballisticops.block;

import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class JammerBlockEntity extends BlockEntity implements software.bernie.geckolib.animatable.GeoBlockEntity {
    // 0.6: drawn by GeckoLib
    private final software.bernie.geckolib.animatable.instance.AnimatableInstanceCache geoCache =
            software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);

    @Override
    public void registerControllers(software.bernie.geckolib.animatable.manager.AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public software.bernie.geckolib.animatable.instance.AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    public JammerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.JAMMER, pos, state);
    }

    public static void serverTick(World world, BlockPos pos, BlockState state, JammerBlockEntity be) {
        if (!(world instanceof ServerWorld sw) || !state.get(JammerBlock.ACTIVE)) return;
        if (com.ballisticops.missile.Emp.disabled(sw, pos)) return;
        long t = sw.getTime();
        if (t % 20 == 0) Jamming.refresh(sw, pos);
        Vec3d c = Vec3d.ofCenter(pos).add(0, 0.6, 0);
        if (t % 40 == 0) Fx.soundAround(sw, c, ModSounds.JAMMER_HUM, 20, 0.6f, 1.0f);
        if (t % 6 == 0) Fx.particles(sw, ParticleTypes.ELECTRIC_SPARK, c.x, c.y + 0.4, c.z, 2, 0.25, 0.3, 0.25, 0.05, 48, false);
    }
}
