package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import com.ballisticops.block.FlakBlockEntity;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.util.math.MathHelper;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.base.BoneSnapshots;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.base.RenderPassInfo;

/** GeckoLib renderer of the flak gun (0.5): the carriage turns, the barrel elevates and recoils when it fires. */
public class FlakRenderer<R extends BlockEntityRenderState & GeoRenderState> extends GeoBlockRenderer<FlakBlockEntity, R> {
    private static final DataTicket<float[]> DATA = DataTicket.create("ballisticops_flak", float[].class);

    public FlakRenderer() {
        super(new DefaultedBlockGeoModel<>(BallisticOps.id("flak")));
    }

    @Override
    public void addRenderData(FlakBlockEntity flak, Void relatedObject, R renderState, float partialTick) {
        float yaw = MathHelper.lerpAngleDegrees(partialTick, flak.lastClientYaw, flak.clientYaw);
        float elev = MathHelper.lerp(partialTick, flak.lastClientElev, flak.clientElev);
        float since = flak.getWorld() == null ? 99.0f : flak.getWorld().getTime() - flak.lastShot() + partialTick;
        float recoil = since < 0.0f || since > 10.0f ? 0.0f : (since < 1.5f ? since / 1.5f : 1.0f - (since - 1.5f) / 8.5f);
        renderState.addGeckolibData(DATA, new float[]{yaw, elev, recoil});
    }

    @Override
    public void adjustModelBonesForRender(RenderPassInfo<R> info, BoneSnapshots snapshots) {
        float[] d = info.getGeckolibData(DATA);
        if (d == null) return;
        float yawRad = d[0] * MathHelper.RADIANS_PER_DEGREE;
        float elevRad = d[1] * MathHelper.RADIANS_PER_DEGREE;
        float kick = d[2] * 9.0f;
        snapshots.ifPresent("turret", b -> b.setRotY((float) Math.PI - yawRad));
        snapshots.ifPresent("barrel", b -> b.setRotX(elevRad)
                .setTranslation(0.0f, -(float) Math.sin(elevRad) * kick, (float) Math.cos(elevRad) * kick));
    }

    @Override
    public boolean rendersOutsideBoundingBox() {
        return true;
    }
}
