package com.ballisticops.item;

import com.ballisticops.missile.BombType;
import com.ballisticops.util.Fx;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;

/** A free-fall bomb: right-click a bomber with it to load it into the bomb bay. */
public class BombItem extends Item {
    public final BombType bomb;

    public BombItem(Settings settings, BombType bomb) {
        super(settings);
        this.bomb = bomb;
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        if (context.getWorld() instanceof ServerWorld && context.getPlayer() != null) {
            Fx.actionBar(context.getPlayer(), Text.literal("Right-click a bomber to load the " + bomb.displayName).formatted(Formatting.YELLOW));
        }
        return ActionResult.PASS;
    }
}
