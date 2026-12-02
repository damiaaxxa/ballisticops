package com.ballisticops.client;

import com.ballisticops.block.MissileSegmentBlock;
import com.ballisticops.block.TruckPartBlock;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.registry.ModBlocks;
import com.ballisticops.vehicle.LauncherTruckEntity;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Draws the 8-wheel launcher truck out of stretched block models: twin cabs, chassis, wheels, stabilizer
 * legs, the hydraulic erector with its ram, and the missile (or the ICBM canister) on the rail.
 * Truck-local axes: +Z forward, +Y up, +X to the left; origin on the ground at the entity position.
 */
public class TruckRenderer extends EntityRenderer<LauncherTruckEntity, TruckRenderer.State> {

    public static class State extends EntityRenderState {
        public float yaw;
        public float erect;
        public float legs;
        public float wheel;
        public int tier = -1;
        public int lightCoords = 0xF000F0;
    }

    private static final float[] AXLES = {3.3f, 1.65f, -1.85f, -3.5f};
    private static final float WHEEL_R = 0.72f;

    public TruckRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 1.6f;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(LauncherTruckEntity e, State s, float tickProgress) {
        super.updateRenderState(e, s, tickProgress);
        s.yaw = e.getYaw(tickProgress);
        s.erect = MathHelper.lerp(tickProgress, e.lastErect, e.erect());
        s.legs = MathHelper.lerp(tickProgress, e.lastLegs, e.legs());
        float w0 = e.lastWheel;
        float w1 = e.wheelSpin();
        if (Math.abs(w1 - w0) > 180) w0 = w1;
        s.wheel = MathHelper.lerp(tickProgress, w0, w1);
        MissileTier t = e.loaded();
        s.tier = t == null ? -1 : t.ordinal();
        s.lightCoords = this.getLight(e, tickProgress);
    }

    private static BlockState part(int p) {
        return ModBlocks.TRUCK_PART.getDefaultState().with(TruckPartBlock.PART, p);
    }

    private static void box(MatrixStack m, OrderedRenderCommandQueue q, int p, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        m.push();
        m.translate(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1));
        m.scale(Math.abs(x1 - x0), Math.abs(y1 - y0), Math.abs(z1 - z0));
        q.submitBlock(m, part(p), light, OverlayTexture.DEFAULT_UV, 0);
        m.pop();
    }

    /** Same box on both sides of the truck (x and -x). */
    private static void pair(MatrixStack m, OrderedRenderCommandQueue q, int p, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        box(m, q, p, x0, y0, z0, x1, y1, z1, light);
        box(m, q, p, -x1, y0, z0, -x0, y1, z1, light);
    }

    @Override
    public void render(State s, MatrixStack m, OrderedRenderCommandQueue q, CameraRenderState camera) {
        int L = s.lightCoords;
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-s.yaw));

        // --- chassis
        box(m, q, TruckPartBlock.DARK, -1.1f, 0.75f, -4.6f, 1.1f, 1.15f, 4.6f, L);
        box(m, q, TruckPartBlock.DARK, -1.5f, 0.7f, 4.5f, 1.5f, 1.15f, 4.8f, L);           // front bumper
        box(m, q, TruckPartBlock.OLIVE, -1.4f, 1.15f, -4.6f, 1.4f, 1.45f, 2.6f, L);        // deck
        pair(m, q, TruckPartBlock.OLIVE, 1.25f, 1.15f, -4.4f, 1.62f, 1.35f, 4.3f, L);      // fenders
        pair(m, q, TruckPartBlock.OLIVE, 0.85f, 1.45f, -3.8f, 1.4f, 2.0f, 1.9f, L);        // equipment boxes
        pair(m, q, TruckPartBlock.DARK, 0.9f, 1.45f, 1.95f, 1.35f, 2.3f, 2.55f, L);        // exhaust stacks / tanks
        box(m, q, TruckPartBlock.DARK, -0.5f, 1.45f, -4.55f, 0.5f, 1.95f, -3.7f, L);       // erector pivot bracket

        // --- twin cabs (the missile nose rests between them, like on the MAZ-543)
        pair(m, q, TruckPartBlock.OLIVE, 0.35f, 1.15f, 2.7f, 1.48f, 2.85f, 4.6f, L);
        pair(m, q, TruckPartBlock.OLIVE, 0.4f, 2.85f, 2.9f, 1.42f, 2.95f, 4.4f, L);        // cab roof
        pair(m, q, TruckPartBlock.GLASS, 0.45f, 2.05f, 4.6f, 1.38f, 2.7f, 4.64f, L);       // windshields
        pair(m, q, TruckPartBlock.GLASS, 1.48f, 2.05f, 3.2f, 1.5f, 2.6f, 4.4f, L);         // side windows
        pair(m, q, TruckPartBlock.LIGHT, 1.0f, 1.2f, 4.8f, 1.35f, 1.42f, 4.84f, L);        // headlights

        // --- wheels (8), turning when it drives
        for (float z : AXLES) {
            wheel(m, q, 1.12f, 1.62f, z, s.wheel, L);
            wheel(m, q, -1.62f, -1.12f, z, s.wheel, L);
        }

        // --- stabilizer legs: come down to the ground when deploying
        float foot = 1.1f - s.legs * 1.1f;
        for (float z : new float[]{2.25f, -4.25f}) {
            pair(m, q, TruckPartBlock.DARK, 1.6f, Math.min(foot + 0.08f, 1.3f), z - 0.14f, 1.82f, 1.4f, z + 0.14f, L);
            pair(m, q, TruckPartBlock.DARK, 1.5f, foot, z - 0.32f, 1.95f, foot + 0.1f, z + 0.32f, L);
        }

        // --- erector: rotates about the pivot at the rear, from flat (nose forward) to vertical
        float theta = 90.0f * s.erect;
        float alpha = 90.0f - theta;
        float py = (float) LauncherTruckEntity.PIVOT.y;
        float pz = (float) LauncherTruckEntity.PIVOT.z;
        // hydraulic ram from the deck to the rail
        double ar = Math.toRadians(alpha);
        float railY = 3.2f;
        float ay = py + (float) (railY * Math.cos(ar) - 0.1 * Math.sin(ar));
        float az = pz + (float) (railY * Math.sin(ar) + 0.1 * Math.cos(ar));
        float by = 1.45f;
        float bz = -1.0f;
        float dy = ay - by;
        float dz = az - bz;
        float len = (float) Math.sqrt(dy * dy + dz * dz);
        float phi = (float) Math.toDegrees(Math.atan2(dz, dy));
        m.push();
        m.translate(0.0f, by, bz);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(phi));
        box(m, q, TruckPartBlock.DARK, -0.2f, 0.0f, -0.2f, 0.2f, len * 0.6f, 0.2f, L);
        box(m, q, TruckPartBlock.CANISTER, -0.12f, len * 0.55f, -0.12f, 0.12f, len, 0.12f, L);
        m.pop();

        m.push();
        m.translate(0.0f, py, pz);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(alpha));
        // rail space: +Y along the rail, the missile sits on the -Z side
        box(m, q, TruckPartBlock.DARK, -0.35f, -0.2f, -0.1f, 0.35f, 8.2f, 0.22f, L);
        float gap = (float) LauncherTruckEntity.RAIL_GAP;
        MissileTier tier = MissileTier.byIndex(s.tier);
        if (tier != null) {
            if (tier == MissileTier.ICBM) {
                // Topol-M style transport-launch canister
                float top = tier.segments + 0.6f;
                m.push();
                m.translate(-0.66f, 0.1f, -gap - 0.66f);
                m.scale(1.32f, top, 1.32f);
                q.submitBlock(m, part(TruckPartBlock.TUBE), L, OverlayTexture.DEFAULT_UV, 0);
                m.pop();
                box(m, q, TruckPartBlock.DARK, -0.7f, top + 0.1f, -gap - 0.7f, 0.7f, top + 0.3f, -gap + 0.7f, L);
            } else {
                BlockState base = ModBlocks.MISSILE_SEGMENT.getDefaultState().with(MissileSegmentBlock.KIND, MathHelper.clamp(tier.renderKind, 1, 13));
                for (int i = 0; i < tier.segments; i++) {
                    m.push();
                    m.translate(-0.5f, 0.3f + i, -gap - 0.5f);
                    q.submitBlock(m, base.with(MissileSegmentBlock.SEG, Math.min(7, i)), L, OverlayTexture.DEFAULT_UV, 0);
                    m.pop();
                }
            }
            // clamps holding the missile on the rail
            for (float c : new float[]{1.4f, Math.max(2.4f, tier.segments - 1.4f)}) {
                box(m, q, TruckPartBlock.OLIVE, -0.62f, c, -gap - 0.62f, 0.62f, c + 0.22f, 0.12f, L);
            }
        }
        m.pop();

        m.pop();
        super.render(s, m, q, camera);
    }

    private static void wheel(MatrixStack m, OrderedRenderCommandQueue q, float x0, float x1, float z, float spin, int light) {
        m.push();
        m.translate(x0, WHEEL_R, z);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(spin));
        m.translate(0.0f, -WHEEL_R, -WHEEL_R);
        m.scale(x1 - x0, WHEEL_R * 2, WHEEL_R * 2);
        q.submitBlock(m, part(TruckPartBlock.WHEEL), light, OverlayTexture.DEFAULT_UV, 0);
        m.pop();
    }

    @Override
    protected Box getBoundingBox(LauncherTruckEntity entity) {
        return entity.getBoundingBox().expand(6.0, 9.0, 6.0);
    }
}
