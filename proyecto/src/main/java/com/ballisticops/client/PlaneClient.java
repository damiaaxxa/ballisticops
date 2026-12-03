package com.ballisticops.client;

import com.ballisticops.missile.BombEntity;
import com.ballisticops.network.PlaneControlPayload;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.vehicle.PlaneEntity;
import com.ballisticops.vehicle.PlaneType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

/** Client side of the bombers (0.5): pilot input, animations, engine sounds and effects. */
public final class PlaneClient implements PlaneEntity.ClientHook {
    public static final PlaneClient INSTANCE = new PlaneClient();
    /** Hold to look around without turning the plane. */
    public static KeyBinding freeLook;
    /** 0.6: switch between free flight (mouse = stick) and mouse aim. */
    public static KeyBinding flightMode;
    /** Free flight is the default: loops, rolls, inverted flight. */
    public static boolean freeMode = true;
    // mouse movement captured as a self-centering virtual stick
    private static double mouseX;
    private static double mouseY;
    private static float stickPitch;
    private static float stickRoll;

    private static final Random RNG = Random.create();
    /** Glow sprite for the tracers (captured when the particle textures load). */
    public static net.minecraft.client.particle.SpriteProvider glowSprites;

    private float aimYaw;
    private float aimPitch;
    private int aimPlane = -1;

    private static final class State {
        PlaneSound engine;
        PlaneSound engine2;
        PlaneSound engineFar;
        PlaneSound siren;
        PlaneSound wind;
        PlaneSound guns;
        PlaneSound gunsFar;
        int volley;
        boolean wasAirborne;
        float lastYaw;
        float lastPitch;
    }

    private PlaneClient() {
    }

    private static State state(PlaneEntity plane) {
        if (!(plane.clientData instanceof State)) plane.clientData = new State();
        return (State) plane.clientData;
    }

    public static boolean pilotedByMe(PlaneEntity plane) {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        return p != null && plane.getControllingPassenger() == p;
    }

    // ------------------------------------------------------------------ input

    @Override
    public PlaneEntity.PilotInput input(PlaneEntity plane) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || plane.getControllingPassenger() != p) return null;
        boolean free = freeLook != null && freeLook.isPressed();
        if (aimPlane != plane.getId()) {
            aimPlane = plane.getId();
            aimYaw = p.getYaw();
            aimPitch = p.getPitch();
        }
        if (!free) {
            aimYaw = p.getYaw();
            aimPitch = p.getPitch();
        }
        PlayerInput in = p.input.playerInput;
        boolean fire = mc.currentScreen == null && mc.options.attackKey.isPressed();
        return new PlaneEntity.PilotInput(aimYaw, aimPitch, in.forward(), in.backward(), in.left(), in.right(), in.jump(), in.sprint(),
                freeMode, stickPitch, stickRoll, fire);
    }

    /** True while the mouse flies the plane instead of turning the head (free flight, not looking around). */
    public static boolean capturesMouse(ClientPlayerEntity p) {
        return freeMode && p.getVehicle() instanceof PlaneEntity plane && plane.getControllingPassenger() == p
                && !(freeLook != null && freeLook.isPressed());
    }

    /** The chase camera of free flight is on: the vanilla crosshair means nothing there. */
    public static boolean hidesCrosshair() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null && capturesMouse(mc.player) && !mc.options.getPerspective().isFirstPerson();
    }

    /** Mouse movement (already scaled by sensitivity and invert-Y) pushed into the virtual stick. */
    public static void stick(double dx, double dy) {
        mouseX += dx;
        mouseY += dy;
    }

    /** Once per client tick: the stick follows the mouse and springs back to the centre when it stops. */
    public static void tickStick(MinecraftClient mc) {
        if (flightMode != null) {
            while (flightMode.wasPressed()) {
                freeMode = !freeMode;
                if (mc.player != null) mc.player.sendMessage(net.minecraft.text.Text.literal(freeMode
                        ? "Free flight: mouse = stick (up/down pitch, left/right roll), A/D rudder"
                        : "Mouse aim: the plane flies where you look").formatted(net.minecraft.util.Formatting.YELLOW), true);
            }
        }
        float k = 0.02f;
        stickPitch = MathHelper.clamp((float) (-mouseY * k), -1.0f, 1.0f);
        stickRoll = MathHelper.clamp((float) (mouseX * k), -1.0f, 1.0f);
        mouseX *= 0.55;
        mouseY *= 0.55;
        if (mc.player == null || !capturesMouse(mc.player)) {
            mouseX = 0.0;
            mouseY = 0.0;
        }
    }

    @Override
    public void sendControl(PlaneEntity plane, int flags, float crashSpeed) {
        if (!ClientPlayNetworking.canSend(PlaneControlPayload.ID)) return;
        org.joml.Quaternionf q = plane.orientation();
        ClientPlayNetworking.send(new PlaneControlPayload(plane.getId(), plane.throttle(), plane.roll(), (float) plane.speed(), flags, crashSpeed,
                q.x, q.y, q.z, q.w));
    }

    // ------------------------------------------------------------------ animation, sound, effects

    @Override
    public void tick(PlaneEntity plane) {
        MinecraftClient mc = MinecraftClient.getInstance();
        State st = state(plane);
        boolean mine = pilotedByMe(plane);
        if (!mine) {
            // Remote planes: move the control surfaces from how the plane turns.
            float dYaw = MathHelper.wrapDegrees(plane.getYaw() - st.lastYaw);
            float dPitch = plane.getPitch() - st.lastPitch;
            plane.yawInput += (MathHelper.clamp(dYaw / 2.0f, -1.0f, 1.0f) - plane.yawInput) * 0.3f;
            plane.pitchInput += (MathHelper.clamp(dPitch / 2.0f, -1.0f, 1.0f) - plane.pitchInput) * 0.3f;
            plane.rollInput += (MathHelper.clamp((plane.roll() - plane.lastRoll) / 2.5f, -1.0f, 1.0f) - plane.rollInput) * 0.3f;
        }
        st.lastYaw = plane.getYaw();
        st.lastPitch = plane.getPitch();
        // engines and moving parts
        float rpmTarget = plane.dead() ? 0.0f : plane.throttle() > 0.01f ? 0.28f + plane.throttle() * 0.72f : (plane.hasPassengers() ? 0.18f : 0.0f);
        plane.rpm += (rpmTarget - plane.rpm) * (rpmTarget > plane.rpm ? 0.04f : 0.02f);
        plane.propAngle += plane.rpm * 64.0f;
        if (plane.propAngle >= 360.0f) {
            plane.propAngle -= 360.0f;
            plane.lastPropAngle -= 360.0f;
        }
        plane.gearAnim = approach(plane.gearAnim, plane.gearUp() ? 1.0f : 0.0f, 0.035f);
        plane.doorAnim = approach(plane.doorAnim, plane.flag(PlaneEntity.F_DOORS) ? 1.0f : 0.0f, 0.08f);
        plane.yokeAnim = approach(plane.yokeAnim, plane.flag(PlaneEntity.F_YOKE) ? 1.0f : 0.0f, 0.16f);
        plane.brakeAnim = approach(plane.brakeAnim, plane.brakes() && plane.airborne() ? 1.0f : 0.0f, 0.1f);
        // sounds
        var sm = mc.getSoundManager();
        if (plane.rpm > 0.02f) {
            if (st.engine == null || st.engine.isDone()) {
                st.engine = new PlaneSound(plane, PlaneSound.Kind.ENGINE);
                sm.play(st.engine);
            }
            if (st.engineFar == null || st.engineFar.isDone()) {
                st.engineFar = new PlaneSound(plane, PlaneSound.Kind.ENGINE_FAR);
                sm.play(st.engineFar);
            }
            if (plane.type.props.length > 1 && (st.engine2 == null || st.engine2.isDone())) {
                st.engine2 = new PlaneSound(plane, PlaneSound.Kind.ENGINE, 1.023f);
                sm.play(st.engine2);
            }
        }
        if (plane.type == PlaneType.DIVE && (st.siren == null || st.siren.isDone()) && plane.getPitch() > 30.0f && plane.airborne()) {
            st.siren = new PlaneSound(plane, PlaneSound.Kind.SIREN);
            sm.play(st.siren);
        }
        boolean aboard = mc.getCameraEntity() != null && mc.getCameraEntity().getVehicle() == plane;
        if (aboard && (st.wind == null || st.wind.isDone())) {
            st.wind = new PlaneSound(plane, PlaneSound.Kind.WIND);
            sm.play(st.wind);
        }
        if (plane.type.fighter() && plane.flag(PlaneEntity.F_GUNS)) {
            if (st.guns == null || st.guns.isDone()) {
                st.guns = new PlaneSound(plane, PlaneSound.Kind.GUNS);
                sm.play(st.guns);
            }
            if (st.gunsFar == null || st.gunsFar.isDone()) {
                st.gunsFar = new PlaneSound(plane, PlaneSound.Kind.GUNS_FAR);
                sm.play(st.gunsFar);
            }
            if (plane.age % 2 == 0) tracers(mc, plane, st);
        }
        effects(plane, st);
    }

    /** Same cadence and aim as the server's guns: one pair of guns every two ticks, converging on the gunsight. */
    private static void tracers(MinecraftClient mc, PlaneEntity plane, State st) {
        PlaneType t = plane.type;
        int pairs = t.guns.length / 2;
        int k = st.volley++ % pairs;
        Vec3d aim = plane.gunAim();
        Vec3d pv = new Vec3d(plane.getX() - plane.lastX, plane.getY() - plane.lastY, plane.getZ() - plane.lastZ);
        Vec3d fwd = plane.forward();
        for (int side = 0; side < 2; side++) {
            Vec3d m = plane.muzzle(k * 2 + side);
            // muzzle flash and a wisp of gun smoke
            Vec3d f = m.add(fwd.multiply(0.35));
            ClientFx.spawn(ModParticles.SPARK, f.x, f.y, f.z, fwd.x * 0.3 + pv.x, fwd.y * 0.3 + pv.y, fwd.z * 0.3 + pv.z);
            if (RNG.nextInt(3) == 0) ClientFx.spawn(ModParticles.TRAIL_THIN, m.x, m.y, m.z, pv.x * 0.3, 0.0, pv.z * 0.3);
            if (glowSprites == null || mc.world == null) continue;
            Vec3d dir = aim.subtract(m).normalize();
            dir = dir.add(RNG.nextGaussian() * 0.006, RNG.nextGaussian() * 0.006, RNG.nextGaussian() * 0.006).normalize();
            Vec3d v = dir.multiply(com.ballisticops.vehicle.Bullets.SPEED).add(pv);
            Vec3d start = m.add(dir.multiply(0.6));
            mc.particleManager.addParticle(new com.ballisticops.client.particle.TracerParticle(mc.world, start.x, start.y, start.z,
                    v.x, v.y, v.z, glowSprites.getSprite(RNG), com.ballisticops.vehicle.Bullets.LIFE, 0.16f, 7.0f, 1.0f, 0.86f, 0.5f));
        }
    }

    private static float approach(float v, float t, float step) {
        return v < t ? Math.min(t, v + step) : Math.max(t, v - step);
    }

    private void effects(PlaneEntity plane, State st) {
        PlaneType t = plane.type;
        Vec3d back = Vec3d.fromPolar(plane.getPitch(), plane.getYaw()).multiply(-1.0);
        double speed = plane.speed();
        boolean high = plane.getY() > 200.0;
        float hp = plane.health() / t.health;
        for (int i = 0; i < t.props.length; i++) {
            Vec3d hub = t.props[i];
            Vec3d exhaust = plane.toWorld(hub.add(0.0, 0.0, 0.9));
            // exhaust smoke at power
            if (plane.rpm > 0.3f && plane.age % 3 == i % 3) {
                ClientFx.spawn(ModParticles.TRAIL_THIN, exhaust.x, exhaust.y, exhaust.z, back.x * 0.05, 0.01, back.z * 0.05);
            }
            // contrails up high: the classic bomber stream
            if (high && plane.airborne() && plane.rpm > 0.3f) {
                Vec3d c = plane.toWorld(hub.add(0.0, 0.0, 2.2));
                ClientFx.spawn(ModParticles.CONTRAIL, c.x, c.y, c.z, 0.0, 0.0, 0.0);
            }
            // prop wash blowing dust on the ground
            if (!plane.airborne() && plane.rpm > 0.55f && plane.age % 3 == 0) {
                Vec3d g = plane.toWorld(new Vec3d(hub.x, 0.2, hub.z + 2.0));
                ClientFx.spawn(ModParticles.DUST_CLOUD, g.x, g.y, g.z, back.x * 0.25 + RNG.nextGaussian() * 0.04, 0.03,
                        back.z * 0.25 + RNG.nextGaussian() * 0.04);
            }
        }
        // damage: smoke, then fire
        if (hp < 0.5f && plane.age % 2 == 0) {
            Vec3d e = plane.toWorld(t.props[0].add(0.0, 0.1, 1.2));
            ClientFx.spawn(ModParticles.SMOKE_DARK, e.x, e.y, e.z, RNG.nextGaussian() * 0.03, 0.03, RNG.nextGaussian() * 0.03);
        }
        if (plane.flag(PlaneEntity.F_BURNING)) {
            Vec3d e = plane.toWorld(t.props[t.props.length - 1].add(0.0, 0.0, 1.4));
            ClientFx.spawn(ModParticles.FLAME_BIG, e.x, e.y, e.z, back.x * 0.1 + RNG.nextGaussian() * 0.03, 0.04, back.z * 0.1 + RNG.nextGaussian() * 0.03);
            ClientFx.spawn(ModParticles.SMOKE_DARK, e.x, e.y + 0.2, e.z, RNG.nextGaussian() * 0.04, 0.05, RNG.nextGaussian() * 0.04);
        }
        // wingtip vortices in hard, fast turns
        if (plane.airborne() && speed > t.maxSpeed * 0.8 && Math.abs(plane.roll()) > 35.0f) {
            double hs = halfSpan(t);
            for (int s = -1; s <= 1; s += 2) {
                Vec3d tip = plane.toWorld(new Vec3d(s * hs, t.axisY - 0.2 + Math.abs(s) * 0.25, t.seats[0].z + 0.8));
                ClientFx.spawn(ModParticles.VAPOR, tip.x, tip.y, tip.z, 0.0, 0.0, 0.0);
            }
        }
        // touchdown puff
        if (st.wasAirborne && !plane.airborne()) {
            Vec3d g = plane.getEntityPos();
            ClientFx.burst(ModParticles.DUST_CLOUD, g.x, g.y + 0.2, g.z, 10, 1.2, 0.1, 1.2, 0.05);
        }
        st.wasAirborne = plane.airborne();
    }

    public static double halfSpan(PlaneType t) {
        return t.halfSpan;
    }

    // ------------------------------------------------------------------ bombs

    public static void bombTick(BombEntity bomb) {
        if (!bomb.clientStarted) {
            bomb.clientStarted = true;
            MinecraftClient.getInstance().getSoundManager().play(new BombWhistleSound(bomb));
        }
        if (bomb.life() % 2 == 0 && !bomb.chuteOpen()) {
            ClientFx.spawn(ModParticles.TRAIL_THIN, bomb.getX(), bomb.getY() + 0.3, bomb.getZ(), 0.0, 0.0, 0.0);
        }
    }
}
