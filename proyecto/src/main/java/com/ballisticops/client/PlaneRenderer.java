package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import com.ballisticops.vehicle.PlaneEntity;
import com.ballisticops.vehicle.PlaneType;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.base.BoneSnapshots;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.base.RenderPassInfo;

/**
 * GeckoLib renderer of the bombers (0.5). The plane is turned in full 3D (yaw, pitch and roll around the
 * fuselage axis), and every moving part is driven from the flight state: propellers, landing gear, bomb bay
 * doors, dive brakes, the bomb yoke, ailerons, elevators, rudders and the gun turrets.
 */
public class PlaneRenderer<R extends EntityRenderState & GeoRenderState> extends GeoEntityRenderer<PlaneEntity, R> {
    private static final DataTicket<float[]> DATA = DataTicket.create("ballisticops_plane", float[].class);
    private static final float RAD = MathHelper.RADIANS_PER_DEGREE;
    // indices into DATA
    private static final int QX = 0, QY = 1, QZ = 2, PROP = 3, GEAR = 4, DOOR = 5, YOKE = 6, BRAKE = 7, AIL = 8,
            ELEV = 9, RUD = 10, RPM = 11, BOMB = 12, AGE = 13, QW = 14;

    private final PlaneType type;

    public PlaneRenderer(EntityRendererFactory.Context ctx, PlaneType type) {
        super(ctx, new DefaultedEntityGeoModel<PlaneEntity>(BallisticOps.id(type.model))
                .withAltTexture(BallisticOps.id("aircraft"))
                .withAltAnimations(BallisticOps.id("aircraft")));
        this.type = type;
        this.shadowRadius = type.width * 0.5f;
    }

    @Override
    public void addRenderData(PlaneEntity plane, Void relatedObject, R renderState, float partialTick) {
        float[] d = new float[15];
        org.joml.Quaternionf q = plane.orientation(partialTick);
        d[QX] = q.x;
        d[QY] = q.y;
        d[QZ] = q.z;
        d[QW] = q.w;
        d[PROP] = MathHelper.lerp(partialTick, plane.lastPropAngle, plane.propAngle);
        d[GEAR] = MathHelper.lerp(partialTick, plane.lastGearAnim, plane.gearAnim);
        d[DOOR] = MathHelper.lerp(partialTick, plane.lastDoorAnim, plane.doorAnim);
        d[YOKE] = MathHelper.lerp(partialTick, plane.lastYokeAnim, plane.yokeAnim);
        d[BRAKE] = MathHelper.lerp(partialTick, plane.lastBrakeAnim, plane.brakeAnim);
        d[AIL] = plane.rollInput;
        d[ELEV] = plane.pitchInput;
        d[RUD] = plane.yawInput;
        d[RPM] = plane.rpm;
        d[BOMB] = plane.bombs().size();
        d[AGE] = plane.age + partialTick;
        renderState.addGeckolibData(DATA, d);
    }

    @Override
    public void adjustRenderPose(RenderPassInfo<R> info) {
        float[] d = info.getGeckolibData(DATA);
        if (d == null) return;
        MatrixStack ms = info.poseStack();
        // 0.6: full 3D attitude around the fuselage axis
        ms.translate(0.0f, type.axisY, 0.0f);
        ms.multiply(new org.joml.Quaternionf(d[QX], d[QY], d[QZ], d[QW]));
        ms.translate(0.0f, -type.axisY, 0.0f);
    }

    @Override
    public void adjustModelBonesForRender(RenderPassInfo<R> info, BoneSnapshots snapshots) {
        float[] d = info.getGeckolibData(DATA);
        if (d == null) return;
        // propellers (outboard engines turn the other way) and the blur disc at speed
        boolean blur = d[RPM] > 0.35f;
        for (int i = 1; i <= type.props.length; i++) {
            float dir = (i % 2 == 0) ? -1.0f : 1.0f;
            float a = (d[PROP] * dir + i * 37.0f) * RAD;
            snapshots.ifPresent("prop_" + i, b -> b.setRotZ(a));
            snapshots.ifPresent("blur_" + i, b -> b.skipRender(!blur));
        }
        // landing gear
        float g = smooth(d[GEAR]);
        switch (type) {
            case DIVE -> {
                snapshots.ifPresent("gear_l", b -> b.setRotZ(g * 88.0f * RAD));
                snapshots.ifPresent("gear_r", b -> b.setRotZ(-g * 88.0f * RAD));
                snapshots.ifPresent("gear_t", b -> b.setRotX(g * 70.0f * RAD));
            }
            case MEDIUM -> {
                snapshots.ifPresent("gear_l", b -> b.setRotX(-g * 92.0f * RAD));
                snapshots.ifPresent("gear_r", b -> b.setRotX(-g * 92.0f * RAD));
                snapshots.ifPresent("gear_n", b -> b.setRotX(-g * 95.0f * RAD));
            }
            case HEAVY -> {
                snapshots.ifPresent("gear_l", b -> b.setRotX(g * 88.0f * RAD));
                snapshots.ifPresent("gear_r", b -> b.setRotX(g * 88.0f * RAD));
                snapshots.ifPresent("gear_t", b -> b.setRotX(g * 80.0f * RAD));
            }
            case FIGHTER_LIGHT -> {
                // narrow track, the legs fold outward into the wings
                snapshots.ifPresent("gear_l", b -> b.setRotZ(-g * 90.0f * RAD));
                snapshots.ifPresent("gear_r", b -> b.setRotZ(g * 90.0f * RAD));
                snapshots.ifPresent("gear_t", b -> b.setRotX(g * 75.0f * RAD));
            }
            case FIGHTER_MID, FIGHTER_HEAVY -> {
                // wide track, the legs fold inward toward the fuselage
                snapshots.ifPresent("gear_l", b -> b.setRotZ(g * 88.0f * RAD));
                snapshots.ifPresent("gear_r", b -> b.setRotZ(-g * 88.0f * RAD));
                snapshots.ifPresent("gear_t", b -> b.setRotX(g * 75.0f * RAD));
            }
        }
        // bomb bay doors
        float door = smooth(d[DOOR]) * 88.0f * RAD;
        snapshots.ifPresent("door_l", b -> b.setRotZ(-door));
        snapshots.ifPresent("door_r", b -> b.setRotZ(door));
        // dive brakes
        float brake = smooth(d[BRAKE]) * 65.0f * RAD;
        snapshots.ifPresent("brake_l", b -> b.setRotX(brake));
        snapshots.ifPresent("brake_r", b -> b.setRotX(brake));
        // the bomb on its yoke swings clear of the propeller
        boolean hasBomb = d[BOMB] > 0.5f;
        // fighter-bomber: one bomb under each wing, the right one goes first
        snapshots.ifPresent("bomb_l", b -> b.skipRender(d[BOMB] < 0.5f).skipChildrenRender(d[BOMB] < 0.5f));
        snapshots.ifPresent("bomb_r", b -> b.skipRender(d[BOMB] < 1.5f).skipChildrenRender(d[BOMB] < 1.5f));
        float yoke = smooth(d[YOKE]) * 62.0f * RAD;
        snapshots.ifPresent("bomb_yoke", b -> b.setRotX(yoke).skipRender(!hasBomb).skipChildrenRender(!hasBomb));
        // control surfaces
        float ail = MathHelper.clamp(d[AIL], -1.0f, 1.0f) * 20.0f * RAD;
        float elev = MathHelper.clamp(d[ELEV], -1.0f, 1.0f) * 18.0f * RAD;
        float rud = MathHelper.clamp(d[RUD], -1.0f, 1.0f) * 20.0f * RAD;
        snapshots.ifPresent("aileron_l", b -> b.setRotX(ail));
        snapshots.ifPresent("aileron_r", b -> b.setRotX(-ail));
        snapshots.ifPresent("elev_l", b -> b.setRotX(elev));
        snapshots.ifPresent("elev_r", b -> b.setRotX(elev));
        snapshots.ifPresent("rudder", b -> b.setRotY(rud));
        snapshots.ifPresent("rudder_l", b -> b.setRotY(rud));
        snapshots.ifPresent("rudder_r", b -> b.setRotY(rud));
        // gunners scanning the sky
        float t = d[AGE];
        snapshots.ifPresent("turret_top", b -> b.setRotY((float) Math.sin(t * 0.021) * 1.4f));
        snapshots.ifPresent("turret_chin", b -> b.setRotY((float) Math.sin(t * 0.017 + 1.3) * 0.7f));
        snapshots.ifPresent("turret_ball", b -> b.setRotY((float) Math.sin(t * 0.013 + 2.1) * 2.0f));
        snapshots.ifPresent("rear_guns", b -> b.setRotY((float) Math.sin(t * 0.025 + 0.7) * 0.45f));
    }

    private static float smooth(float x) {
        x = MathHelper.clamp(x, 0.0f, 1.0f);
        return x * x * (3.0f - 2.0f * x);
    }

    @Override
    public RenderLayer getRenderType(R renderState, Identifier texture) {
        return RenderLayers.entityTranslucent(texture);
    }

    /** 0.6: drawn as far as it is known (also outside the rendered terrain, and past entity culling of other mods). */
    @Override
    public boolean shouldRender(PlaneEntity plane, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
        return plane.shouldRender(x, y, z) && frustum.isVisible(getBoundingBox(plane));
    }

    /** Far away the chunk under the plane may not be loaded here: it flies in daylight, not in the dark. */
    @Override
    protected int getSkyLight(PlaneEntity plane, net.minecraft.util.math.BlockPos pos) {
        if (!plane.getEntityWorld().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) return 15;
        return super.getSkyLight(plane, pos);
    }

    @Override
    protected Box getBoundingBox(PlaneEntity plane) {
        double s = type.halfSpan + 2.0;
        return plane.getBoundingBox().expand(s, 3.0, s);
    }
}
