package com.ballisticops.item;

import com.ballisticops.block.RadarBlockEntity;
import com.ballisticops.registry.ModComponents;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.minecraft.component.type.TooltipDisplayComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.world.World;

import java.util.function.Consumer;

/**
 * 0.6: field radio. Right-click a radar to tune it; then, carried anywhere in the inventory, it repeats that
 * radar's voice alerts (and shows the INCOMING warning) wherever you are in the same dimension.
 */
public class RadioItem extends Item {
    public RadioItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        PlayerEntity player = context.getPlayer();
        if (player == null || !(world.getBlockEntity(context.getBlockPos()) instanceof RadarBlockEntity rb)) return ActionResult.PASS;
        if (world instanceof ServerWorld sw) {
            context.getStack().set(ModComponents.RADIO_RADAR, GlobalPos.create(sw.getRegistryKey(), context.getBlockPos().toImmutable()));
            Fx.soundTo((ServerPlayerEntity) player, ModSounds.RADIO_SQUELCH, player.getX(), player.getEyeY(), player.getZ(), 0.6f, 1.0f);
            Fx.actionBar(player, Text.literal("Radio tuned to Radar MK " + rb.tier() + " at " + context.getBlockPos().toShortString())
                    .formatted(Formatting.GREEN));
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!(world instanceof ServerWorld sw)) return ActionResult.SUCCESS;
        GlobalPos g = stack.get(ModComponents.RADIO_RADAR);
        if (g == null) {
            Fx.actionBar(user, Text.literal("Not tuned: right-click a Radar with the radio").formatted(Formatting.GRAY));
            return ActionResult.SUCCESS;
        }
        if (user.isSneaking()) {
            stack.remove(ModComponents.RADIO_RADAR);
            Fx.actionBar(user, Text.literal("Radio switched off").formatted(Formatting.GRAY));
            return ActionResult.SUCCESS;
        }
        ServerWorld rw = sw.getServer().getWorld(g.dimension());
        if (rw == null || !rw.isChunkLoaded(g.pos().getX() >> 4, g.pos().getZ() >> 4)
                || !(rw.getBlockEntity(g.pos()) instanceof RadarBlockEntity rb)) {
            Fx.actionBar(user, Text.literal("No signal from the radar at " + g.pos().toShortString()).formatted(Formatting.RED));
            return ActionResult.SUCCESS;
        }
        String status = !rb.isEnabled() ? "OFFLINE" : rb.isJammed() ? "JAMMED" : rb.isAlert() ? "MISSILE ALERT" : "airspace clear";
        Fx.actionBar(user, Text.literal("Radar MK " + rb.tier() + ": " + status + " (" + rb.blips().size() + " contacts)")
                .formatted(rb.isAlert() ? Formatting.RED : Formatting.GREEN));
        return ActionResult.SUCCESS;
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return stack.contains(ModComponents.RADIO_RADAR);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, TooltipDisplayComponent display, Consumer<Text> textConsumer,
                              TooltipType type) {
        GlobalPos g = stack.get(ModComponents.RADIO_RADAR);
        textConsumer.accept(g == null ? Text.literal("Not tuned: right-click a Radar").formatted(Formatting.GRAY)
                : Text.literal("Tuned to the radar at " + g.pos().toShortString()).formatted(Formatting.AQUA));
    }

    /** True if the player carries a radio tuned to that radar (same dimension). */
    public static boolean tunedTo(ServerPlayerEntity p, ServerWorld world, BlockPos radar) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (s.getItem() instanceof RadioItem) {
                GlobalPos g = s.get(ModComponents.RADIO_RADAR);
                if (g != null && g.pos().equals(radar) && g.dimension() == world.getRegistryKey()) return true;
            }
        }
        return false;
    }

}
