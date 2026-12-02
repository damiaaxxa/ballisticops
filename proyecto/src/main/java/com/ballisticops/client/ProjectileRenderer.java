package com.ballisticops.client;

import com.ballisticops.block.MissileSegmentBlock;
import com.ballisticops.missile.RenderedProjectile;
import com.ballisticops.registry.ModBlocks;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Renders missiles, interceptors and bomblets with the same 3D block models used on the launch pad,
 * stacked segment by segment and rotated to point along the flight direction.
 */
public class ProjectileRenderer<T extends Entity & RenderedProjectile> extends EntityRenderer<T, ProjectileRenderer.State> {

    public static class State extends EntityRenderState {
        public float yaw;
        public float pitch;
        public int kind = 1;
        public int segments = 1;
        public int segStart = 0;
        public float scale = 1.0f;
        public int lightCoords = 0xF000F0;
    }

    public ProjectileRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(T entity, State state, float tickProgress) {
        super.updateRenderState(entity, state, tickProgress);
        state.yaw = entity.getYaw(tickProgress);
        state.pitch = entity.getPitch(tickProgress);
        state.kind = MathHelper.clamp(entity.renderKind(), 1, 13);
        state.segStart = MathHelper.clamp(entity.renderSegStart(), 0, 7);
        state.segments = MathHelper.clamp(entity.renderSegments(), 1, 8 - state.segStart);
        state.scale = entity.renderScale();
        state.lightCoords = this.getLight(entity, tickProgress);
    }

    @Override
    public void render(State state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState) {
        matrices.push();
        // Model is built pointing up (+Y). Tilt it forward, then turn it to the flight heading.
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-state.yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0f + state.pitch));
        matrices.scale(state.scale, state.scale, state.scale);
        BlockState base = ModBlocks.MISSILE_SEGMENT.getDefaultState().with(MissileSegmentBlock.KIND, state.kind);
        for (int i = 0; i < state.segments; i++) {
            matrices.push();
            matrices.translate(-0.5f, (float) i, -0.5f);
            queue.submitBlock(matrices, base.with(MissileSegmentBlock.SEG, state.segStart + i), state.lightCoords, OverlayTexture.DEFAULT_UV, 0);
            matrices.pop();
        }
        matrices.pop();
        super.render(state, matrices, queue, cameraState);
    }

    @Override
    protected Box getBoundingBox(T entity) {
        return entity.getBoundingBox().expand(9.0);
    }
}
