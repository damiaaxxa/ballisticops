package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import com.ballisticops.block.BlastHatchBlockEntity;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.base.BoneSnapshots;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.base.RenderPassInfo;

/** 0.6: the blast hatches: the leaves swing up on their hinges (one model per size, 1x1 to 5x5). */
public class HatchRenderer<R extends BlockEntityRenderState & GeoRenderState> extends GeoBlockRenderer<BlastHatchBlockEntity, R> {
    private static final DataTicket<float[]> DATA = DataTicket.create("ballisticops_hatch", float[].class);
    private static final float OPEN_ANGLE = 100.0f * MathHelper.RADIANS_PER_DEGREE;

    public HatchRenderer() {
        super(new DefaultedBlockGeoModel<BlastHatchBlockEntity>(BallisticOps.id("blast_hatch_1")) {
            @Override
            public Identifier getModelResource(GeoRenderState state) {
                float[] d = state.getGeckolibData(DATA);
                int n = d == null ? 1 : MathHelper.clamp((int) d[1], 1, 5);
                return BallisticOps.id("block/blast_hatch_" + n);
            }

            @Override
            public Identifier getTextureResource(GeoRenderState state) {
                return BallisticOps.id("textures/block/blast_hatch.png");
            }
        });
    }

    @Override
    public void addRenderData(BlastHatchBlockEntity hatch, Void relatedObject, R renderState, float partialTick) {
        float p = MathHelper.lerp(partialTick, hatch.lastClientProgress, hatch.clientProgress);
        // heavy leaves: slow start, slow stop
        float e = p * p * (3.0f - 2.0f * p);
        renderState.addGeckolibData(DATA, new float[]{e, hatch.size()});
    }

    @Override
    public void adjustModelBonesForRender(RenderPassInfo<R> info, BoneSnapshots snapshots) {
        float[] d = info.getGeckolibData(DATA);
        if (d == null) return;
        float a = d[0] * OPEN_ANGLE;
        snapshots.ifPresent("leaf_a", b -> b.setRotZ(a));
        snapshots.ifPresent("leaf_b", b -> b.setRotZ(-a));
    }

    @Override
    public boolean rendersOutsideBoundingBox() {
        return true;
    }
}
