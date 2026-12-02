package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * Smooth, round missiles (0.5): every missile is drawn as a real surface of revolution with many sides
 * instead of stacked blocks, so it looks round and its nose comes to a clean point.
 * The model points up (+Y), the nozzle exit is at y = 0 and it is centred on x = z = 0 (units: blocks).
 */
public final class MissileMesh {
    private MissileMesh() {
    }

    /** A fin (or a wing when count = 2), sizes in model units (16 = 1 block). */
    public record Fin(float y0, float root, float tip, float span, float sweep, float thick, float rootR, int count, int tex) {
    }

    public record Shape(String name, int segments, float length, float nozzleTop, float[] ys, float[] rs, Fin[] fins, int finTextures) {
        float radiusAt(float y) {
            if (y <= ys[0]) return rs[0];
            for (int i = 1; i < ys.length; i++) {
                if (y <= ys[i]) {
                    float y0 = ys[i - 1];
                    float y1 = ys[i];
                    if (y1 - y0 < 1.0E-4f) continue;
                    return MathHelper.lerp((y - y0) / (y1 - y0), rs[i - 1], rs[i]);
                }
            }
            return rs[rs.length - 1];
        }
    }

    private static final int SIDES = 28;
    private static final float[] COS = new float[SIDES + 1];
    private static final float[] SIN = new float[SIDES + 1];

    static {
        for (int i = 0; i <= SIDES; i++) {
            // start at -45 degrees so each quarter of the skin sits centred on one side (-Z, -X, +Z, +X)
            double a = Math.toRadians(-45.0) + i * Math.PI * 2 / SIDES;
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
        }
    }

    public static Shape shape(int kind) {
        Shape s = kind >= 1 && kind < MissileShapes.ALL.length ? MissileShapes.ALL[kind] : null;
        return s != null ? s : MissileShapes.ALL[1];
    }

    private static Identifier tex(String path) {
        return Identifier.of(BallisticOps.MOD_ID, path);
    }

    /**
     * Draws the part of a missile between the heights fromSeg and toSeg (in blocks, 0 = nozzle exit),
     * with fromSeg placed at the current origin.
     */
    public static void submit(MatrixStack matrices, OrderedRenderCommandQueue queue, int kind, float fromSeg, float toSeg, int light) {
        Shape s = shape(kind);
        float ya = Math.max(0.0f, fromSeg * 16.0f);
        float yb = Math.min(s.length, toSeg * 16.0f);
        if (yb - ya < 0.01f) return;
        Identifier skin = tex("textures/entity/missile/" + s.name + ".png");
        float bodyFrom = Math.max(ya, s.nozzleTop);
        if (yb > bodyFrom) {
            queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(skin), (e, vc) -> surface(vc, e, s, bodyFrom, yb, ya, light, false));
        }
        if (ya < s.nozzleTop) {
            float nTop = Math.min(yb, s.nozzleTop);
            queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(tex("textures/block/missile/nozzle_side.png")),
                    (e, vc) -> surface(vc, e, s, ya, nTop, ya, light, true));
        }
        // ends: the nozzle exit at the bottom, flat caps where the missile is cut (stages)
        if (ya < 0.01f) {
            queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(tex("textures/block/missile/nozzle.png")),
                    (e, vc) -> disc(vc, e, 0.0f, s.radiusAt(0.0f), false, light));
        } else if (s.radiusAt(ya) > 0.05f) {
            float r = s.radiusAt(ya);
            queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(tex("textures/block/missile/" + s.name + "_cap.png")),
                    (e, vc) -> disc(vc, e, 0.0f, r, false, light));
        }
        if (s.radiusAt(yb) > 0.05f) {
            float r = s.radiusAt(yb);
            float h = (yb - ya) / 16.0f;
            queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(tex("textures/block/missile/" + s.name + "_cap.png")),
                    (e, vc) -> disc(vc, e, h, r, true, light));
        }
        for (int t = 0; t < s.finTextures; t++) {
            int texIndex = t;
            boolean any = false;
            for (Fin f : s.fins) {
                float mid = f.y0 + (f.root + f.sweep + f.tip) * 0.5f;
                if (f.tex == t && mid >= ya && mid <= yb) any = true;
            }
            if (!any) continue;
            queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(tex("textures/block/missile/" + s.name + "_fin" + t + ".png")),
                    (e, vc) -> {
                        for (Fin f : s.fins) {
                            float mid = f.y0 + (f.root + f.sweep + f.tip) * 0.5f;
                            if (f.tex == texIndex && mid >= ya && mid <= yb) fin(vc, e, f, ya, light);
                        }
                    });
        }
    }

    /** The round skin between heights y0 and y1 (model units), origin at height base. */
    private static void surface(VertexConsumer vc, MatrixStack.Entry e, Shape s, float y0, float y1, float base, int light, boolean nozzle) {
        // rings: the profile points inside the range plus the two cut heights
        float[] ys = new float[s.ys.length + 3];
        float[] rs = new float[s.ys.length + 3];
        int n = 0;
        float below = s.radiusAt(y0 - 1.0E-3f);
        float above = s.radiusAt(y0 + 1.0E-3f);
        if (!nozzle && y0 > 0.01f && below < above - 0.05f && Math.abs(y0 - base) > 1.0E-3f) {
            // shoulder where the body is wider than the part below it (seen from underneath)
            ys[n] = y0;
            rs[n++] = below;
        }
        ys[n] = y0;
        rs[n++] = above;
        for (int i = 0; i < s.ys.length; i++) {
            if (s.ys[i] > y0 + 1.0E-3f && s.ys[i] < y1 - 1.0E-3f) {
                ys[n] = s.ys[i];
                rs[n++] = s.rs[i];
            }
        }
        ys[n] = y1;
        rs[n++] = s.radiusAt(y1 - 1.0E-3f);
        float len = s.segments * 16.0f;
        for (int k = 0; k + 1 < n; k++) {
            float ya = ys[k];
            float yb = ys[k + 1];
            float ra = rs[k];
            float rb = rs[k + 1];
            if (ra < 1.0E-3f && rb < 1.0E-3f) continue;
            float dy = yb - ya;
            float dr = rb - ra;
            // outward normal of a cone segment: (cos, -dr/dy, sin), or straight up/down for a step
            float ny;
            float nr;
            if (Math.abs(dy) < 1.0E-4f) {
                ny = dr < 0 ? 1.0f : -1.0f;
                nr = 0.0f;
            } else {
                float slope = -dr / dy;
                float l = MathHelper.sqrt(1.0f + slope * slope);
                ny = slope / l;
                nr = 1.0f / l;
            }
            float va = nozzle ? 1.0f - ya / Math.max(1.0f, s.nozzleTop) : 1.0f - ya / len;
            float vb = nozzle ? 1.0f - yb / Math.max(1.0f, s.nozzleTop) : 1.0f - yb / len;
            float pa = (ya - base) / 16.0f;
            float pb = (yb - base) / 16.0f;
            for (int i = 0; i < SIDES; i++) {
                float u0 = 1.0f - (float) i / SIDES;
                float u1 = 1.0f - (float) (i + 1) / SIDES;
                vertex(vc, e, COS[i] * ra / 16.0f, pa, SIN[i] * ra / 16.0f, u0, va, COS[i] * nr, ny, SIN[i] * nr, light);
                vertex(vc, e, COS[i + 1] * ra / 16.0f, pa, SIN[i + 1] * ra / 16.0f, u1, va, COS[i + 1] * nr, ny, SIN[i + 1] * nr, light);
                vertex(vc, e, COS[i + 1] * rb / 16.0f, pb, SIN[i + 1] * rb / 16.0f, u1, vb, COS[i + 1] * nr, ny, SIN[i + 1] * nr, light);
                vertex(vc, e, COS[i] * rb / 16.0f, pb, SIN[i] * rb / 16.0f, u0, vb, COS[i] * nr, ny, SIN[i] * nr, light);
            }
        }
    }

    /** Flat round end (h in blocks, r in model units). */
    private static void disc(VertexConsumer vc, MatrixStack.Entry e, float h, float r, boolean up, int light) {
        float rr = r / 16.0f;
        float ny = up ? 1.0f : -1.0f;
        for (int i = 0; i < SIDES; i++) {
            float c0 = COS[i];
            float s0 = SIN[i];
            float c1 = COS[i + 1];
            float s1 = SIN[i + 1];
            vertex(vc, e, 0, h, 0, 0.5f, 0.5f, 0, ny, 0, light);
            vertex(vc, e, 0, h, 0, 0.5f, 0.5f, 0, ny, 0, light);
            vertex(vc, e, c1 * rr, h, s1 * rr, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f, 0, ny, 0, light);
            vertex(vc, e, c0 * rr, h, s0 * rr, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f, 0, ny, 0, light);
        }
    }

    /** A thin trapezoid fin (or wing) with thickness, repeated around the body. */
    private static void fin(VertexConsumer vc, MatrixStack.Entry e, Fin f, float base, int light) {
        int count = Math.max(1, f.count);
        for (int k = 0; k < count; k++) {
            // fins sit on the +X, +Z, -X, -Z sides (wings: +X and -X)
            double a = count == 2 ? k * Math.PI : k * Math.PI / 2;
            float cx = (float) Math.cos(a);
            float cz = (float) Math.sin(a);
            float px = -cz;
            float pz = cx;
            float r0 = f.rootR;
            float r1 = f.rootR + f.span;
            float[][] pts = {
                    {r0, f.y0}, {r0, f.y0 + f.root}, {r1, f.y0 + f.sweep + f.tip}, {r1, f.y0 + f.sweep}
            };
            float t = f.thick * 0.5f;
            float h = Math.max(1.0f, f.root + f.sweep);
            for (int side = -1; side <= 1; side += 2) {
                float o = side * t;
                float[][] q = new float[4][];
                for (int i = 0; i < 4; i++) {
                    int j = side > 0 ? i : 3 - i;
                    float rad = pts[j][0];
                    float y = pts[j][1];
                    q[i] = new float[]{(cx * rad + px * o) / 16.0f, (y - base) / 16.0f, (cz * rad + pz * o) / 16.0f,
                            (rad - r0) / Math.max(1.0f, f.span), 1.0f - (y - f.y0) / h};
                }
                for (float[] v : q) vertex(vc, e, v[0], v[1], v[2], v[3], v[4], px * side, 0, pz * side, light);
            }
            // outer edge and leading / trailing edges
            edge(vc, e, pts[2], pts[3], cx, cz, px, pz, t, base, cx, 0, cz, light);
            edge(vc, e, pts[1], pts[2], cx, cz, px, pz, t, base, 0, 1, 0, light);
            edge(vc, e, pts[3], pts[0], cx, cz, px, pz, t, base, 0, -1, 0, light);
        }
    }

    private static void edge(VertexConsumer vc, MatrixStack.Entry e, float[] a, float[] b, float cx, float cz, float px, float pz,
                             float t, float base, float nx, float ny, float nz, int light) {
        float[][] c = {{a[0], a[1], -t}, {b[0], b[1], -t}, {b[0], b[1], t}, {a[0], a[1], t}};
        for (float[] p : c) {
            vertex(vc, e, (cx * p[0] + px * p[2]) / 16.0f, (p[1] - base) / 16.0f, (cz * p[0] + pz * p[2]) / 16.0f,
                    0.02f, 0.5f, nx, ny, nz, light);
        }
    }

    private static void vertex(VertexConsumer vc, MatrixStack.Entry e, float x, float y, float z, float u, float v,
                               float nx, float ny, float nz, int light) {
        vc.vertex(e, x, y, z).color(255, 255, 255, 255).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(e, nx, ny, nz);
    }
}
