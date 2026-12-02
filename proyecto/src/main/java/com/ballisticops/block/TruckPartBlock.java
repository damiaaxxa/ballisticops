package com.ballisticops.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;

/**
 * Not a real block: holds the models used to draw the launcher truck (each part is a unit cube or a
 * cylinder stretched into place by {@link com.ballisticops.client.TruckRenderer}).
 */
public class TruckPartBlock extends Block {
    public static final IntProperty PART = IntProperty.of("part", 0, 7);
    public static final int OLIVE = 0;
    public static final int DARK = 1;
    public static final int TIRE = 2;
    public static final int GLASS = 3;
    public static final int CANISTER = 4;
    public static final int LIGHT = 5;
    public static final int WHEEL = 6;
    public static final int TUBE = 7;

    public TruckPartBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(PART, 0));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }
}
