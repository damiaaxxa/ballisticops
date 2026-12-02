package com.ballisticops.item;

import com.ballisticops.block.LaunchPadFrameBlock;
import com.ballisticops.block.LaunchPadHelper;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.registry.ModBlocks;
import com.ballisticops.util.Fx;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class MissileItem extends Item {
    public final MissileTier tier;

    public MissileItem(Settings settings, MissileTier tier) {
        super(settings);
        this.tier = tier;
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        BlockPos pos = context.getBlockPos();
        BlockState state = world.getBlockState(pos);
        PlayerEntity player = context.getPlayer();
        if (player == null) return ActionResult.PASS;
        BlockPos core = null;
        if (state.isOf(ModBlocks.LAUNCH_PAD_CORE)) core = pos;
        else if (state.isOf(ModBlocks.LAUNCH_PAD_FRAME)) core = LaunchPadFrameBlock.corePos(pos, state);
        if (core == null) {
            if (world instanceof ServerWorld) {
                Fx.actionBar(player, Text.literal("Right-click a Launch Pad to load this missile").formatted(Formatting.YELLOW));
            }
            return ActionResult.PASS;
        }
        if (world instanceof ServerWorld sw) LaunchPadHelper.loadMissile(sw, core, tier, player, context.getStack());
        return ActionResult.SUCCESS;
    }
}
