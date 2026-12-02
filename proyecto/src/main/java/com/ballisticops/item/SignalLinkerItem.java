package com.ballisticops.item;

import com.ballisticops.block.LinkHelper;
import com.ballisticops.registry.ModComponents;
import com.ballisticops.util.Fx;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

public class SignalLinkerItem extends Item {
    public SignalLinkerItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        PlayerEntity player = context.getPlayer();
        if (player == null) return ActionResult.PASS;
        return LinkHelper.use(context.getWorld(), context.getBlockPos(), player, context.getStack());
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user.isSneaking()) {
            stack.remove(ModComponents.LINK_SOURCE);
            stack.remove(ModComponents.LINK_PAD);
            stack.remove(ModComponents.LINK_LAPTOP);
            if (world instanceof ServerWorld) Fx.actionBar(user, Text.literal("Signal Linker cleared").formatted(Formatting.GRAY));
            return ActionResult.SUCCESS;
        }
        return ActionResult.PASS;
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return stack.contains(ModComponents.LINK_SOURCE);
    }
}
