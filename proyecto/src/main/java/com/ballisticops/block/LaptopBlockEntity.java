package com.ballisticops.block;

import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.util.LinkFx;
import com.mojang.serialization.Codec;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LaptopBlockEntity extends BlockEntity implements software.bernie.geckolib.animatable.GeoBlockEntity {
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

    public static final int MAX_LINKS = 8;
    public static final int MAX_RADARS = 8;
    public static final int MAX_HISTORY = 16;
    private final List<BlockPos> links = new ArrayList<>();
    private final List<BlockPos> radars = new ArrayList<>();
    private final List<BlockPos> history = new ArrayList<>();
    /** Half-typed coordinates per launch pad ("x;y;z"), so nothing is lost when the screen closes. */
    private final Map<BlockPos, String> drafts = new LinkedHashMap<>();

    public LaptopBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LAPTOP, pos, state);
    }

    public List<BlockPos> links() {
        return links;
    }

    public List<BlockPos> radars() {
        return radars;
    }

    public List<BlockPos> history() {
        return history;
    }

    public Map<BlockPos, String> drafts() {
        return drafts;
    }

    /** @return index of the new link, -1 if already linked, -2 if full. */
    public int addLink(BlockPos pad) {
        return add(links, pad, MAX_LINKS);
    }

    public int addRadar(BlockPos radar) {
        return add(radars, radar, MAX_RADARS);
    }

    private int add(List<BlockPos> list, BlockPos pos, int max) {
        BlockPos p = pos.toImmutable();
        if (list.contains(p)) return -1;
        if (list.size() >= max) return -2;
        list.add(p);
        markDirty();
        return list.size() - 1;
    }

    public void removeLink(BlockPos pad) {
        if (links.remove(pad)) {
            drafts.remove(pad);
            markDirty();
        }
    }

    public void removeRadar(BlockPos radar) {
        if (radars.remove(radar)) markDirty();
    }

    public void addHistory(BlockPos target) {
        BlockPos t = target.toImmutable();
        history.remove(t);
        history.add(0, t);
        while (history.size() > MAX_HISTORY) history.remove(history.size() - 1);
        markDirty();
    }

    public void clearHistory() {
        history.clear();
        markDirty();
    }

    public void setDraft(BlockPos pad, String text) {
        if (!links.contains(pad)) return;
        String t = text.length() > 40 ? text.substring(0, 40) : text;
        if (t.replace(";", "").isBlank()) drafts.remove(pad);
        else drafts.put(pad.toImmutable(), t);
        markDirty();
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        view.put("links", BlockPos.CODEC.listOf(), new ArrayList<>(links));
        view.put("radars", BlockPos.CODEC.listOf(), new ArrayList<>(radars));
        view.put("history", BlockPos.CODEC.listOf(), new ArrayList<>(history));
        view.put("draftPads", BlockPos.CODEC.listOf(), new ArrayList<>(drafts.keySet()));
        view.put("draftTexts", Codec.STRING.listOf(), new ArrayList<>(drafts.values()));
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        links.clear();
        radars.clear();
        history.clear();
        drafts.clear();
        view.read("links", BlockPos.CODEC.listOf()).ifPresent(links::addAll);
        view.read("radars", BlockPos.CODEC.listOf()).ifPresent(radars::addAll);
        view.read("history", BlockPos.CODEC.listOf()).ifPresent(history::addAll);
        List<BlockPos> pads = view.read("draftPads", BlockPos.CODEC.listOf()).orElse(List.of());
        List<String> texts = view.read("draftTexts", Codec.STRING.listOf()).orElse(List.of());
        for (int i = 0; i < Math.min(pads.size(), texts.size()); i++) drafts.put(pads.get(i), texts.get(i));
    }

    public static void serverTick(World world, BlockPos pos, BlockState state, LaptopBlockEntity be) {
        if (!(world instanceof ServerWorld sw)) return;
        LinkFx.tick(sw, pos, be.links, ParticleTypes.ELECTRIC_SPARK);
        LinkFx.tick(sw, pos, be.radars, ParticleTypes.GLOW);
    }
}
