package com.ballisticops.item;

import com.ballisticops.registry.ModEntities;
import com.ballisticops.util.Fx;
import com.ballisticops.vehicle.LauncherTruckEntity;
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

/** Places a missile launcher truck, facing the way the player looks. */
public class LauncherTruckItem extends Item {
    public LauncherTruckItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        if (!(context.getWorld() instanceof ServerWorld world)) return ActionResult.SUCCESS;
        BlockPos pos = context.getBlockPos();
        BlockPos at = world.getBlockState(pos).isReplaceable() ? pos : pos.offset(context.getSide());
        PlayerEntity player = context.getPlayer();
        LauncherTruckEntity truck = new LauncherTruckEntity(ModEntities.LAUNCHER_TRUCK, world);
        float yaw = player != null ? player.getYaw() : 0.0f;
        truck.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0.0f);
        if (!world.isSpaceEmpty(truck)) {
            if (player != null) Fx.actionBar(player, Text.literal("Not enough room for the truck here").formatted(Formatting.RED));
            return ActionResult.FAIL;
        }
        world.spawnEntity(truck);
        if (player != null) {
            context.getStack().decrementUnlessCreative(1, player);
            Fx.actionBar(player, Text.literal("Launcher truck ready. Right-click it with a missile to load it, right-click to drive, "
                    + "sneak + right-click for the launch panel.").formatted(Formatting.GREEN));
        }
        Fx.soundAround(world, Vec3d.ofCenter(at), SoundEvents.BLOCK_ANVIL_PLACE, 24, 0.7f, 0.6f);
        return ActionResult.SUCCESS;
    }
}
