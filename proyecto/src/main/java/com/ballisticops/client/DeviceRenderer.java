package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.base.BoneSnapshots;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.base.RenderPassInfo;

import java.util.function.BiConsumer;

/**
 * 0.6: GeckoLib renderer of the base devices (laptop, siren, jammer, interceptor launcher, fuel tank, assembly
 * table). All share one texture atlas; each may pass a few numbers from its block entity to animate its bones.
 */
public class DeviceRenderer<T extends BlockEntity & GeoBlockEntity, R extends BlockEntityRenderState & GeoRenderState>
        extends GeoBlockRenderer<T, R> {
    private static final DataTicket<float[]> DATA = DataTicket.create("ballisticops_device", float[].class);

    /** Numbers taken from the block entity for this frame. */
    public interface Data<T> {
        float[] get(T be, float partialTick);
    }

    private final Data<T> data;
    private final BiConsumer<float[], BoneSnapshots> bones;

    public DeviceRenderer(String model, Data<T> data, BiConsumer<float[], BoneSnapshots> bones) {
        super(new DefaultedBlockGeoModel<T>(BallisticOps.id(model)).withAltTexture(BallisticOps.id("devices")));
        this.data = data;
        this.bones = bones;
    }

    @Override
    public void addRenderData(T be, Void relatedObject, R renderState, float partialTick) {
        if (data != null) renderState.addGeckolibData(DATA, data.get(be, partialTick));
    }

    @Override
    public void adjustModelBonesForRender(RenderPassInfo<R> info, BoneSnapshots snapshots) {
        if (bones == null) return;
        float[] d = info.getGeckolibData(DATA);
        if (d != null) bones.accept(d, snapshots);
    }

    @Override
    public boolean rendersOutsideBoundingBox() {
        return true;
    }
}
