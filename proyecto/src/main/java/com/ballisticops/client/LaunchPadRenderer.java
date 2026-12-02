package com.ballisticops.client;

import com.ballisticops.block.LaunchPadBlockEntity;
import com.ballisticops.block.MissileSegmentBlock;
import com.ballisticops.registry.ModBlocks;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Draws the missile standing on a launch pad as one smooth round model (the segment blocks are invisible). */
public class LaunchPadRenderer implements BlockEntityRenderer<LaunchPadBlockEntity, LaunchPadRenderer.State> {

    public static class State extends BlockEntityRenderState {
        public int kind;
        public int segments;
        public int missileLight;
    }

    public LaunchPadRenderer(BlockEntityRendererFactory.Context ctx) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(LaunchPadBlockEntity pad, State state, float tickProgress, Vec3d cameraPos,
                                  ModelCommandRenderer.CrumblingOverlayCommand crumblingOverlay) {
        BlockEntityRenderState.updateBlockEntityRenderState(pad, state, crumblingOverlay);
        state.kind = 0;
        state.segments = 0;
        World world = pad.getWorld();
        if (world == null) return;
        BlockPos core = pad.getPos();
        int light = 0;
        for (int i = 1; i <= 8; i++) {
            BlockState s = world.getBlockState(core.up(i));
            if (!s.isOf(ModBlocks.MISSILE_SEGMENT) || s.get(MissileSegmentBlock.SEG) != i - 1) break;
            if (i == 1) state.kind = s.get(MissileSegmentBlock.KIND);
            else if (s.get(MissileSegmentBlock.KIND) != state.kind) break;
            state.segments = i;
            if (i == 1 || i == 3) {
                // the segment blocks themselves are dark inside: take the light of the air around them
                for (Direction d : Direction.Type.HORIZONTAL) {
                    light = Math.max(light, WorldRenderer.getLightmapCoordinates(world, core.up(i).offset(d)));
                }
            }
        }
        state.missileLight = light;
    }

    @Override
    public void render(State state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState) {
        if (state.segments <= 0) return;
        matrices.push();
        matrices.translate(0.5f, 1.0f, 0.5f);
        MissileMesh.submit(matrices, queue, state.kind, 0, state.segments, state.missileLight);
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
