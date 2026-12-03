package com.ballisticops.block;

import com.ballisticops.registry.ModBlockEntities;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;

public class FuelTankBlockEntity extends BlockEntity implements software.bernie.geckolib.animatable.GeoBlockEntity {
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

    public static final int CAPACITY = 32;
    private int fuel;

    public FuelTankBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FUEL_TANK, pos, state);
    }

    public int fuel() {
        return fuel;
    }

    public void add(int n) {
        fuel = Math.min(CAPACITY, fuel + n);
        markDirty();
    }

    public boolean take(int n) {
        if (fuel < n) return false;
        fuel -= n;
        markDirty();
        return true;
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        view.putInt("fuel", fuel);
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        fuel = view.getInt("fuel", 0);
    }
}
