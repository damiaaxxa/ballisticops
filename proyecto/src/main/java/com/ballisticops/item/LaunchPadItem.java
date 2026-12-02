package com.ballisticops.item;

import com.ballisticops.block.LaunchPadHelper;
import com.ballisticops.util.Fx;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class LaunchPadItem extends Item {
    public LaunchPadItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        BlockPos center = context.getBlockPos();
        if (!world.getBlockState(center).isReplaceable()) center = center.offset(context.getSide());
        PlayerEntity player = context.getPlayer();
        if (!LaunchPadHelper.canPlace(world, center)) {
            if (player != null && world instanceof ServerWorld) {
                Fx.actionBar(player, Text.literal("A Launch Pad needs a clear, flat 5x5 area").formatted(Formatting.RED));
            }
            return ActionResult.FAIL;
        }
        if (world instanceof ServerWorld sw) {
            LaunchPadHelper.place(sw, center);
            if (player != null) {
                context.getStack().decrementUnlessCreative(1, player);
                Fx.actionBar(player, Text.literal("Launch Pad deployed. Right-click its center with a missile.").formatted(Formatting.GREEN));
            }
            Fx.soundAround(sw, Vec3d.ofCenter(center), SoundEvents.BLOCK_ANVIL_PLACE, 24, 0.8f, 0.7f);
        }
        return ActionResult.SUCCESS;
    }
}
