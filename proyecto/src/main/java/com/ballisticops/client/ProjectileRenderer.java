package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import com.ballisticops.block.MissileSegmentBlock;
import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.missile.RenderedProjectile;
import com.ballisticops.registry.ModBlocks;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

/**
 * Renders missiles, interceptors and bomblets with the same 3D block models used on the launch pad,
 * stacked segment by segment and rotated to point along the flight direction.
 * Missiles with a burning motor also get a real flame: a long glowing plume with a white-hot core
 * and a bright engine glow that stays visible from far away.
 */
public class ProjectileRenderer<T extends Entity & RenderedProjectile> extends EntityRenderer<T, ProjectileRenderer.State> {

    private static final Identifier PLUME_OUTER = Identifier.of(BallisticOps.MOD_ID, "textures/entity/fx/plume_outer.png");
    private static final Identifier PLUME_CORE = Identifier.of(BallisticOps.MOD_ID, "textures/entity/fx/plume_core.png");
    private static final Identifier GLOW = Identifier.of(BallisticOps.MOD_ID, "textures/entity/fx/engine_glow.png");
    private static final Identifier HALO = Identifier.of(BallisticOps.MOD_ID, "textures/entity/fx/engine_halo.png");

    public static class State extends EntityRenderState {
        public float yaw;
        public float pitch;
        public int kind = 1;
        public int segments = 1;
        public int segStart = 0;
        public float scale = 1.0f;
        public int lightCoords = 0xF000F0;
        // engine flame
        public float plume;
        public float glow;
        public float nozzle = 0.2f;
        public boolean boost;
        public int seed;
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
        state.seed = entity.getId();
        if (entity instanceof MissileEntity m) {
            state.plume = MathHelper.lerp(tickProgress, m.plumePrev, m.plume);
            state.glow = MathHelper.lerp(tickProgress, m.glowPrev, m.glow);
            state.boost = (m.flags() & MissileEntity.FLAG_BOOST) != 0;
            MissileTier t = m.getTier();
            state.nozzle = t == MissileTier.TITAN ? 0.44f : t == MissileTier.ICBM ? 0.31f : t.big() ? 0.22f : 0.19f;
        } else {
            state.plume = 0.0f;
            state.glow = 0.0f;
        }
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
        if (state.glow > 0.01f || state.plume > 0.02f) flame(state, matrices, queue, cameraState);
        super.render(state, matrices, queue, cameraState);
    }

    // ------------------------------------------------------------------ flame

    private static void flame(State s, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cam) {
        float yaw = s.yaw * MathHelper.RADIANS_PER_DEGREE;
        float pitch = s.pitch * MathHelper.RADIANS_PER_DEGREE;
        // nose direction; the flame goes the other way, starting at the nozzle (entity origin)
        Vector3f fwd = new Vector3f(-MathHelper.sin(yaw) * MathHelper.cos(pitch), -MathHelper.sin(pitch), MathHelper.cos(yaw) * MathHelper.cos(pitch));
        Vector3f back = new Vector3f(fwd).negate();
        Vec3d cp = cam.pos;
        Vector3f toCam = new Vector3f((float) (cp.x - s.x), (float) (cp.y - s.y), (float) (cp.z - s.z));
        float dist = toCam.length();

        float time = s.age;
        // turbulent flicker of the flame length and width
        float fl = 1.0f + 0.07f * MathHelper.sin(time * 2.3f + s.seed) + 0.05f * MathHelper.sin(time * 5.9f + s.seed * 0.7f)
                + 0.03f * MathHelper.sin(time * 13.1f);
        float fw = 1.0f + 0.05f * MathHelper.sin(time * 3.7f + 1.3f + s.seed) + 0.03f * MathHelper.sin(time * 11.3f);

        float body = s.segments * s.scale;
        float rn = s.nozzle * s.scale;
        float len = Math.max(rn * 3.0f, s.plume * body) * fl;
        float g = MathHelper.clamp(s.glow, 0.0f, 1.0f);

        matrices.push();
        if (s.plume > 0.02f) {
            // outer flame: yellow edges turning orange towards the tip
            float wOuter = rn * 3.3f * fw * (s.boost ? 0.85f : 1.0f);
            queue.submitCustom(matrices, RenderLayers.eyes(PLUME_OUTER), (entry, vc) ->
                    axial(vc, entry, new Vector3f(fwd).mul(rn * 0.4f), new Vector3f(back).mul(len), wOuter, wOuter, toCam, 1.0f));
            // white-hot core with the shock diamonds
            float wCore = rn * 1.45f * fw;
            float coreLen = len * 0.5f;
            queue.submitCustom(matrices, RenderLayers.eyes(PLUME_CORE), (entry, vc) ->
                    axial(vc, entry, new Vector3f(fwd).mul(rn * 0.2f), new Vector3f(back).mul(coreLen), wCore, wCore, toCam, 1.0f));
        }
        if (g > 0.01f) {
            // Engine glow: white-hot centre with an elongated orange halo, growing with distance so it
            // still shines like a bright star when the missile is far away.
            float far = Math.min(dist, 900.0f);
            float size = (rn * 4.2f + far * 0.011f) * (0.75f + 0.25f * g) * fw;
            Vector3f c = new Vector3f(back).mul(rn * 0.6f);
            float bright = g;
            queue.submitCustom(matrices, RenderLayers.eyes(GLOW), (entry, vc) -> sprite(vc, entry, c, size, toCam, bright));
            float haloLen = (rn * 16.0f + far * 0.025f) * (0.6f + 0.4f * g);
            float haloW = rn * 3.2f + far * 0.007f;
            queue.submitCustom(matrices, RenderLayers.eyes(HALO), (entry, vc) ->
                    axial(vc, entry, new Vector3f(fwd).mul(haloLen * 0.18f), new Vector3f(back).mul(haloLen), haloW, haloW, toCam, bright * 0.9f));
        }
        matrices.pop();
    }

    /** A quad stretched from a to b that turns around its own axis to face the camera (u across, v along). */
    private static void axial(VertexConsumer vc, MatrixStack.Entry e, Vector3f a, Vector3f b, float w0, float w1, Vector3f toCam, float bright) {
        Vector3f axis = new Vector3f(b).sub(a);
        if (axis.lengthSquared() < 1.0E-6f) return;
        axis.normalize();
        Vector3f mid = new Vector3f(a).add(b).mul(0.5f);
        Vector3f view = new Vector3f(toCam).sub(mid);
        Vector3f side = new Vector3f(axis).cross(view);
        if (side.lengthSquared() < 1.0E-6f) side = new Vector3f(axis).cross(Math.abs(axis.y) < 0.9f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0));
        side.normalize();
        Vector3f p1 = new Vector3f(side).mul(-w0).add(a);
        Vector3f p2 = new Vector3f(side).mul(w0).add(a);
        Vector3f p3 = new Vector3f(side).mul(w1).add(b);
        Vector3f p4 = new Vector3f(side).mul(-w1).add(b);
        Vector3f n = view.lengthSquared() > 1.0E-6f ? new Vector3f(view).normalize() : new Vector3f(0, 1, 0);
        quad(vc, e, p1, p2, p3, p4, 0, 0, 1, 0, 1, 1, 0, 1, n, bright);
    }

    /** A round sprite facing the camera. */
    private static void sprite(VertexConsumer vc, MatrixStack.Entry e, Vector3f c, float half, Vector3f toCam, float bright) {
        Vector3f view = new Vector3f(toCam).sub(c);
        if (view.lengthSquared() < 1.0E-6f) return;
        view.normalize();
        Vector3f right = new Vector3f(view).cross(0, 1, 0);
        if (right.lengthSquared() < 1.0E-6f) right.set(1, 0, 0);
        right.normalize();
        Vector3f up = new Vector3f(right).cross(view).normalize();
        right.mul(half);
        up.mul(half);
        Vector3f p1 = new Vector3f(c).sub(right).sub(up);
        Vector3f p2 = new Vector3f(c).add(right).sub(up);
        Vector3f p3 = new Vector3f(c).add(right).add(up);
        Vector3f p4 = new Vector3f(c).sub(right).add(up);
        quad(vc, e, p1, p2, p3, p4, 0, 1, 1, 1, 1, 0, 0, 0, view, bright);
    }

    private static void quad(VertexConsumer vc, MatrixStack.Entry e, Vector3f p1, Vector3f p2, Vector3f p3, Vector3f p4,
                             float u1, float v1, float u2, float v2, float u3, float v3, float u4, float v4, Vector3f n, float bright) {
        int c = MathHelper.clamp((int) (bright * 255.0f), 0, 255);
        // both windings, so it can't be culled from either side
        vertex(vc, e, p1, u1, v1, c, n);
        vertex(vc, e, p2, u2, v2, c, n);
        vertex(vc, e, p3, u3, v3, c, n);
        vertex(vc, e, p4, u4, v4, c, n);
        vertex(vc, e, p4, u4, v4, c, n);
        vertex(vc, e, p3, u3, v3, c, n);
        vertex(vc, e, p2, u2, v2, c, n);
        vertex(vc, e, p1, u1, v1, c, n);
    }

    private static void vertex(VertexConsumer vc, MatrixStack.Entry e, Vector3f p, float u, float v, int c, Vector3f n) {
        vc.vertex(e, p.x, p.y, p.z).color(c, c, c, c).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0)
                .normal(e, n.x, n.y, n.z);
    }

    @Override
    protected Box getBoundingBox(T entity) {
        return entity.getBoundingBox().expand(entity instanceof MissileEntity ? 26.0 : 9.0);
    }
}
