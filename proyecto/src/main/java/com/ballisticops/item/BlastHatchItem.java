package com.ballisticops.item;

import com.ballisticops.block.BlastHatchBlock;
import com.ballisticops.block.BlastHatchBlockEntity;
import com.ballisticops.registry.ModBlocks;
import com.ballisticops.util.Fx;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.component.type.TooltipDisplayComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.List;
import java.util.function.Consumer;

/** 0.6: places a whole blast hatch (its square is centred on the block you aim at, the far side ahead of you). */
public class BlastHatchItem extends Item {
    public final int size;

    public BlastHatchItem(int size, Settings settings) {
        super(settings);
        this.size = size;
    }

    public Block core() {
        return switch (size) {
            case 2 -> ModBlocks.BLAST_HATCH_2;
            case 3 -> ModBlocks.BLAST_HATCH_3;
            case 4 -> ModBlocks.BLAST_HATCH_4;
            case 5 -> ModBlocks.BLAST_HATCH_5;
            default -> ModBlocks.BLAST_HATCH_1;
        };
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        PlayerEntity player = context.getPlayer();
        ItemPlacementContext pc = new ItemPlacementContext(context);
        BlockPos core = pc.canReplaceExisting() ? context.getBlockPos() : context.getBlockPos().offset(context.getSide());
        Direction facing = context.getHorizontalPlayerFacing();
        List<BlockPos> area = BlastHatchBlockEntity.area(core, facing, size);
        for (BlockPos p : area) {
            if (!world.getBlockState(p).isReplaceable() || world.isOutOfHeightLimit(p)) {
                if (player != null && !world.isClient()) {
                    Fx.actionBar(player, Text.literal("Not enough room for a " + size + "x" + size + " hatch").formatted(Formatting.RED));
                }
                return ActionResult.FAIL;
            }
        }
        if (!(world instanceof ServerWorld sw)) return ActionResult.SUCCESS;
        BlockState coreState = core().getDefaultState().with(BlastHatchBlock.FACING, facing).with(BlastHatchBlock.OPEN, false);
        for (BlockPos p : area) {
            if (p.equals(core)) continue;
            sw.setBlockState(p, ModBlocks.BLAST_HATCH_PART.getDefaultState(), Block.NOTIFY_ALL);
        }
        sw.setBlockState(core, coreState, Block.NOTIFY_ALL);
        sw.playSound(null, core, BlockSoundGroup.NETHERITE.getPlaceSound(), SoundCategory.BLOCKS, 1.0f, 0.8f);
        if (player == null || !player.isCreative()) context.getStack().decrement(1);
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, TooltipDisplayComponent display, Consumer<Text> textConsumer,
                              TooltipType type) {
        textConsumer.accept(Text.literal(size + "x" + size + " blocks, opens with redstone or a right click").formatted(Formatting.GRAY));
        if (size == 5) textConsumer.accept(Text.literal("Over a Launch Pad: silo door, opens by itself for each launch").formatted(Formatting.AQUA));
    }
}
