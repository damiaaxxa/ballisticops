package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import com.ballisticops.block.LaunchPadBlockEntity;
import com.ballisticops.block.MissileSegmentBlock;
import com.ballisticops.registry.ModBlocks;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.base.BoneSnapshots;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.base.RenderPassInfo;

/**
 * 0.6: the launch pad's centre in 3D (launch ring over the flame trench, four hold-down clamps, the umbilical
 * mast) plus the missile standing on it as one smooth round model. At T-3 s the umbilical arm swings away,
 * at T-0.5 s the clamps let go.
 */
public class PadRenderer<R extends BlockEntityRenderState & GeoRenderState> extends GeoBlockRenderer<LaunchPadBlockEntity, R> {
    /** kind, segments, missile light, clamp release (0..1), umbilical retract (0..1) */
    private static final DataTicket<float[]> DATA = DataTicket.create("ballisticops_pad", float[].class);

    public PadRenderer() {
        super(new DefaultedBlockGeoModel<LaunchPadBlockEntity>(BallisticOps.id("launch_pad")).withAltTexture(BallisticOps.id("devices")));
    }

    @Override
    public void addRenderData(LaunchPadBlockEntity pad, Void relatedObject, R renderState, float partialTick) {
        int kind = 0;
        int segments = 0;
        int light = 0;
        World world = pad.getWorld();
        if (world != null) {
            BlockPos core = pad.getPos();
            for (int i = 1; i <= 8; i++) {
                BlockState s = world.getBlockState(core.up(i));
                if (!s.isOf(ModBlocks.MISSILE_SEGMENT) || s.get(MissileSegmentBlock.SEG) != i - 1) break;
                if (i == 1) kind = s.get(MissileSegmentBlock.KIND);
                else if (s.get(MissileSegmentBlock.KIND) != kind) break;
                segments = i;
                if (i == 1 || i == 3) {
                    // the segment blocks themselves are dark inside: take the light of the air around them
                    for (Direction d : Direction.Type.HORIZONTAL) {
                        light = Math.max(light, WorldRenderer.getLightmapCoordinates(world, core.up(i).offset(d)));
                    }
                }
            }
        }
        float left = pad.clientTicksLeft(partialTick);
        float clamps;
        float arm;
        if (segments == 0) {
            clamps = 1.0f;
            arm = 1.0f;
        } else if (left < 0.0f) {
            clamps = 0.0f;
            arm = 0.0f;
        } else {
            clamps = MathHelper.clamp((10.0f - left) / 6.0f, 0.0f, 1.0f);
            arm = MathHelper.clamp((60.0f - left) / 30.0f, 0.0f, 1.0f);
        }
        renderState.addGeckolibData(DATA, new float[]{kind, segments, light, ease(clamps), ease(arm)});
    }

    private static float ease(float x) {
        return x * x * (3.0f - 2.0f * x);
    }

    @Override
    public void adjustModelBonesForRender(RenderPassInfo<R> info, BoneSnapshots snapshots) {
        float[] d = info.getGeckolibData(DATA);
        if (d == null) return;
        float clamp = d[3] * 70.0f * MathHelper.RADIANS_PER_DEGREE;
        for (int k = 0; k < 4; k++) {
            double a = k * Math.PI / 2 + Math.PI / 4;
            // tilt outward, about the tangent of the ring
            float rx = (float) (Math.sin(a) * clamp);
            float rz = (float) (Math.cos(a) * clamp);
            snapshots.ifPresent("clamp_" + k, b -> b.setRotX(rx).setRotZ(-rz));
        }
        float swing = d[4] * 100.0f * MathHelper.RADIANS_PER_DEGREE;
        snapshots.ifPresent("umbilical", b -> b.setRotY(swing));
    }

    @Override
    public void render(R state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState) {
        super.render(state, matrices, queue, cameraState);
        float[] d = state.getGeckolibData(DATA);
        if (d == null || d[1] <= 0) return;
        matrices.push();
        matrices.translate(0.5f, 1.0f, 0.5f);
        MissileMesh.submit(matrices, queue, (int) d[0], 0, (int) d[1], (int) d[2]);
        matrices.pop();
    }

    @Override
    public boolean rendersOutsideBoundingBox() {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return 256;
    }
}
