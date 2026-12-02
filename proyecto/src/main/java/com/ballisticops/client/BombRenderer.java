package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import com.ballisticops.missile.BombEntity;
import com.ballisticops.missile.BombType;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.base.BoneSnapshots;
import software.bernie.geckolib.renderer.base.GeoRenderState;
import software.bernie.geckolib.renderer.base.RenderPassInfo;

/** GeckoLib renderer of the falling bombs (0.5): one model per bomb, nose along the flight path, MOAB parachute. */
public class BombRenderer<R extends EntityRenderState & GeoRenderState> extends GeoEntityRenderer<BombEntity, R> {
    private static final DataTicket<float[]> DATA = DataTicket.create("ballisticops_bomb", float[].class);

    public BombRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new Model());
        this.shadowRadius = 0.0f;
    }

    /** Picks the model of the bomb type; all bombs share one texture atlas. */
    private static final class Model extends GeoModel<BombEntity> {
        private static final Identifier[] MODELS = new Identifier[BombType.values().length];
        private static final Identifier TEXTURE = BallisticOps.id("textures/entity/bombs.png");
        private static final Identifier ANIMATIONS = BallisticOps.id("entity/bombs");

        static {
            for (BombType t : BombType.values()) MODELS[t.ordinal()] = BallisticOps.id("entity/" + t.model);
        }

        @Override
        public Identifier getModelResource(GeoRenderState renderState) {
            float[] d = renderState.getGeckolibData(DATA);
            int k = d == null ? 0 : MathHelper.clamp((int) d[3], 0, MODELS.length - 1);
            return MODELS[k];
        }

        @Override
        public Identifier getTextureResource(GeoRenderState renderState) {
            return TEXTURE;
        }

        @Override
        public Identifier getAnimationResource(BombEntity animatable) {
            return ANIMATIONS;
        }
    }

    @Override
    public void addRenderData(BombEntity bomb, Void relatedObject, R renderState, float partialTick) {
        renderState.addGeckolibData(DATA, new float[]{
                MathHelper.lerpAngleDegrees(partialTick, bomb.lastYaw, bomb.getYaw()),
                MathHelper.lerp(partialTick, bomb.lastPitch, bomb.getPitch()),
                MathHelper.lerp(partialTick, bomb.lastChuteAnim, bomb.chuteAnim),
                bomb.bomb().ordinal()});
    }

    @Override
    public void adjustRenderPose(RenderPassInfo<R> info) {
        float[] d = info.getGeckolibData(DATA);
        if (d == null) return;
        MatrixStack ms = info.poseStack();
        ms.translate(0.0f, 0.3f, 0.0f);
        ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f - d[0]));
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-d[1]));
    }

    @Override
    public void adjustModelBonesForRender(RenderPassInfo<R> info, BoneSnapshots snapshots) {
        float[] d = info.getGeckolibData(DATA);
        float chute = d == null ? 0.0f : d[2];
        boolean hide = chute < 0.02f;
        float s = 0.15f + 0.85f * chute;
        snapshots.ifPresent("chute", b -> b.setScale(s, s, s).skipRender(hide).skipChildrenRender(hide));
    }

    @Override
    protected Box getBoundingBox(BombEntity bomb) {
        return bomb.getBoundingBox().expand(3.0);
    }
}
