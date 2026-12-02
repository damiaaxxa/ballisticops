package com.ballisticops.screen;

import com.ballisticops.registry.ModBlocks;
import com.ballisticops.registry.ModItems;
import com.ballisticops.registry.ModScreenHandlers;
import com.ballisticops.registry.ModSounds;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.slot.Slot;
import net.minecraft.sound.SoundCategory;

import java.util.function.Predicate;

/**
 * Missile Assembly Table. Slots: 0 airframe, 1 engines, 2 guidance chip, 3 warhead,
 * 4 upgrade (reserved for future tuning parts, locked for now), 5 output.
 */
public class AssemblyScreenHandler extends ScreenHandler {
    public static final int AIRFRAME = 0;
    public static final int ENGINES = 1;
    public static final int GUIDANCE = 2;
    public static final int WARHEAD = 3;
    public static final int UPGRADE = 4;
    public static final int OUTPUT = 5;
    private static final int PLAYER_START = 6;
    private static final int PLAYER_END = 42;

    private final SimpleInventory input = new SimpleInventory(5);
    private final SimpleInventory output = new SimpleInventory(1);
    private final ScreenHandlerContext context;

    public AssemblyScreenHandler(int syncId, PlayerInventory playerInventory) {
        this(syncId, playerInventory, ScreenHandlerContext.EMPTY);
    }

    public AssemblyScreenHandler(int syncId, PlayerInventory playerInventory, ScreenHandlerContext context) {
        super(ModScreenHandlers.ASSEMBLY, syncId);
        this.context = context;
        this.addSlot(new FilterSlot(input, AIRFRAME, 26, 22, AssemblyRecipes::isAirframe));
        this.addSlot(new FilterSlot(input, ENGINES, 26, 48, s -> s.isOf(ModItems.ROCKET_ENGINE)));
        this.addSlot(new FilterSlot(input, GUIDANCE, 62, 22, s -> s.isOf(ModItems.GUIDANCE_CHIP)));
        this.addSlot(new FilterSlot(input, WARHEAD, 62, 48, AssemblyRecipes::isWarhead));
        this.addSlot(new FilterSlot(input, UPGRADE, 98, 35, s -> false));
        this.addSlot(new OutputSlot(output, 0, 140, 35));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 142));
        input.addListener(this::onContentChanged);
    }

    @Override
    public void onContentChanged(Inventory inventory) {
        super.onContentChanged(inventory);
        if (inventory == input) updateResult();
    }

    private void updateResult() {
        AssemblyRecipes.Result r = AssemblyRecipes.match(input.getStack(AIRFRAME), input.getStack(ENGINES),
                input.getStack(GUIDANCE), input.getStack(WARHEAD));
        output.setStack(0, r == null ? ItemStack.EMPTY : new ItemStack(ModItems.missileFor(r.tier())));
    }

    /** Required engines for the warhead currently in the table (0 if none). Used by the screen hints. */
    public int requiredEngines() {
        AssemblyRecipes.Result r = AssemblyRecipes.forWarhead(input.getStack(WARHEAD));
        return r == null ? 0 : r.engines();
    }

    public ItemStack requiredAirframe() {
        AssemblyRecipes.Result r = AssemblyRecipes.forWarhead(input.getStack(WARHEAD));
        return r == null ? ItemStack.EMPTY : new ItemStack(r.airframe());
    }

    private void consume() {
        AssemblyRecipes.Result r = AssemblyRecipes.match(input.getStack(AIRFRAME), input.getStack(ENGINES),
                input.getStack(GUIDANCE), input.getStack(WARHEAD));
        if (r == null) return;
        input.removeStack(AIRFRAME, 1);
        input.removeStack(ENGINES, r.engines());
        input.removeStack(GUIDANCE, 1);
        input.removeStack(WARHEAD, 1);
        context.run((world, pos) -> world.playSound(null, pos, ModSounds.ASSEMBLY.value(), SoundCategory.BLOCKS, 1.0f, 1.0f));
        updateResult();
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasStack()) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack();
        ItemStack copy = stack.copy();
        if (index == OUTPUT) {
            if (!this.insertItem(stack, PLAYER_START, PLAYER_END, true)) return ItemStack.EMPTY;
        } else if (index < PLAYER_START) {
            if (!this.insertItem(stack, PLAYER_START, PLAYER_END, false)) return ItemStack.EMPTY;
        } else {
            if (!this.insertItem(stack, AIRFRAME, UPGRADE, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setStack(ItemStack.EMPTY);
        else slot.markDirty();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTakeItem(player, stack);
        return copy;
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return ScreenHandler.canUse(context, player, ModBlocks.ASSEMBLY_TABLE);
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        context.run((world, pos) -> this.dropInventory(player, input));
    }

    private static class FilterSlot extends Slot {
        private final Predicate<ItemStack> filter;

        FilterSlot(Inventory inventory, int index, int x, int y, Predicate<ItemStack> filter) {
            super(inventory, index, x, y);
            this.filter = filter;
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            return filter.test(stack);
        }
    }

    private class OutputSlot extends Slot {
        OutputSlot(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            return false;
        }

        @Override
        public void onTakeItem(PlayerEntity player, ItemStack stack) {
            consume();
            super.onTakeItem(player, stack);
        }
    }
}
