package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import com.ballisticops.block.RadarBlockEntity;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.util.math.MathHelper;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.base.BoneSnapshots;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.base.RenderPassInfo;

/** 0.5: the radar as a real 3D dish on a mast that keeps turning while the radar is on (GeckoLib). */
public class RadarRenderer<R extends BlockEntityRenderState & GeoRenderState> extends GeoBlockRenderer<RadarBlockEntity, R> {
    private static final DataTicket<Float> YAW = DataTicket.create("ballisticops_radar_yaw", Float.class);
    private static final DataTicket<Integer> TIER = DataTicket.create("ballisticops_radar_tier", Integer.class);

    public RadarRenderer() {
        super(new DefaultedBlockGeoModel<>(BallisticOps.id("radar")));
    }

    @Override
    public void addRenderData(RadarBlockEntity radar, Void relatedObject, R renderState, float partialTick) {
        float t = radar.getWorld() == null ? 0 : radar.getWorld().getTime() + partialTick;
        float offset = (radar.getPos().hashCode() & 255) * 1.4f;
        // one turn every ~6 seconds when on; parked when off
        float yaw = radar.isEnabled() ? (t * 3.0f + offset) % 360.0f : offset;
        renderState.addGeckolibData(YAW, yaw * MathHelper.RADIANS_PER_DEGREE);
        renderState.addGeckolibData(TIER, radar.tier());
    }

    @Override
    public void adjustModelBonesForRender(RenderPassInfo<R> renderPassInfo, BoneSnapshots snapshots) {
        Float yaw = renderPassInfo.getGeckolibData(YAW);
        Integer tier = renderPassInfo.getGeckolibData(TIER);
        if (yaw != null) snapshots.ifPresent("turret", b -> b.setRotY(yaw));
        int lvl = tier == null ? 1 : tier;
        for (int i = 1; i <= 5; i++) {
            boolean hide = i != lvl;
            snapshots.ifPresent("lamps_t" + i, b -> b.skipRender(hide).skipChildrenRender(hide));
        }
    }

    @Override
    public boolean rendersOutsideBoundingBox() {
        return true;
    }
}
