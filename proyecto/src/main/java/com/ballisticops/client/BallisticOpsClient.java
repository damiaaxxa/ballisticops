package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import com.ballisticops.client.particle.MegaParticle;
import com.ballisticops.missile.BombletEntity;
import com.ballisticops.missile.InterceptorEntity;
import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.SpentStageEntity;
import com.ballisticops.network.EarPayload;
import com.ballisticops.network.MissileTrackPayload;
import com.ballisticops.network.ReconPayload;
import com.ballisticops.network.WarningPayload;
import com.ballisticops.network.WindPayload;
import com.ballisticops.network.FlashPayload;
import com.ballisticops.network.LaptopDataPayload;
import com.ballisticops.network.RadarDataPayload;
import com.ballisticops.network.ShakePayload;
import com.ballisticops.registry.ModEntities;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModScreenHandlers;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import com.ballisticops.network.ClientInfoPayload;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreens;

public class BallisticOpsClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BallisticOpsConfig.load();
        EntityRendererRegistry.register(ModEntities.STRIKER, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.TEMPEST, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.TITAN, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.CLUSTER, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.PERFORATOR, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.NAPALM, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.CRUISE, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.TACTICAL, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.ICBM, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.THERMOBARIC, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.SUPERSONIC, ctx -> new ProjectileRenderer<MissileEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.SPENT_STAGE, ctx -> new ProjectileRenderer<SpentStageEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.INTERCEPTOR, ctx -> new ProjectileRenderer<InterceptorEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.BOMBLET, ctx -> new ProjectileRenderer<BombletEntity>(ctx));
        EntityRendererRegistry.register(ModEntities.LAUNCHER_TRUCK, TruckRenderer::new);
        EntityRendererRegistry.register(ModEntities.GUN_SEAT, net.minecraft.client.render.entity.EmptyEntityRenderer::new);
        // 0.6: every base device is a GeckoLib model
        registerGeoBlock(com.ballisticops.registry.ModBlockEntities.LAUNCH_PAD, ctx -> new PadRenderer<>());
        registerGeoBlock(com.ballisticops.registry.ModBlockEntities.LAPTOP, ctx -> new DeviceRenderer<>("laptop", (DeviceRenderer.Data<com.ballisticops.block.LaptopBlockEntity>) null, null));
        registerGeoBlock(com.ballisticops.registry.ModBlockEntities.FUEL_TANK, ctx -> new DeviceRenderer<>("fuel_tank", (DeviceRenderer.Data<com.ballisticops.block.FuelTankBlockEntity>) null, null));
        registerGeoBlock(com.ballisticops.registry.ModBlockEntities.ASSEMBLY_TABLE, ctx -> new DeviceRenderer<>("assembly_table", (DeviceRenderer.Data<com.ballisticops.block.AssemblyTableBlockEntity>) null, null));
        registerGeoBlock(com.ballisticops.registry.ModBlockEntities.SIREN, ctx -> new DeviceRenderer<>("siren",
                (com.ballisticops.block.SirenBlockEntity be, float pt) -> DeviceAnim.siren(be, pt),
                (d, b) -> {
                    b.ifPresent("head", x -> x.setRotY(d[0]));
                    b.ifPresent("rotor", x -> x.setRotZ(d[1]));
                    b.ifPresent("lamp", x -> x.skipRender(d[2] < 0.5f));
                }));
        registerGeoBlock(com.ballisticops.registry.ModBlockEntities.JAMMER, ctx -> new DeviceRenderer<>("radar_jammer",
                (com.ballisticops.block.JammerBlockEntity be, float pt) -> DeviceAnim.jammer(be, pt),
                (d, b) -> {
                    b.ifPresent("array", x -> x.setRotY(d[0]));
                    b.ifPresent("lamp_on", x -> x.skipRender(d[1] < 0.5f));
                    b.ifPresent("lamp_off", x -> x.skipRender(d[1] >= 0.5f));
                }));
        registerGeoBlock(com.ballisticops.registry.ModBlockEntities.DEFENSE, ctx -> new DeviceRenderer<>("interceptor_launcher",
                (com.ballisticops.block.DefenseBlockEntity be, float pt) -> DeviceAnim.launcher(be, pt),
                (d, b) -> {
                    b.ifPresent("turret", x -> x.setRotY(d[0]));
                    for (int k = 0; k < 8; k++) {
                        boolean loaded = k < d[1];
                        b.ifPresent("cap_" + k, x -> x.skipRender(!loaded));
                    }
                }));
        registerGeoBlock(com.ballisticops.registry.ModBlockEntities.RADAR, ctx -> new RadarRenderer<>());
        // 0.5 air war
        registerGeoBlock(com.ballisticops.registry.ModBlockEntities.FLAK, ctx -> new FlakRenderer<>());
        registerGeoBlock(com.ballisticops.registry.ModBlockEntities.BLAST_HATCH, ctx -> new HatchRenderer<>());
        registerGeoEntity(ModEntities.PLANE_DIVE, ctx -> new PlaneRenderer<>(ctx, com.ballisticops.vehicle.PlaneType.DIVE));
        registerGeoEntity(ModEntities.PLANE_MEDIUM, ctx -> new PlaneRenderer<>(ctx, com.ballisticops.vehicle.PlaneType.MEDIUM));
        registerGeoEntity(ModEntities.PLANE_HEAVY, ctx -> new PlaneRenderer<>(ctx, com.ballisticops.vehicle.PlaneType.HEAVY));
        registerGeoEntity(ModEntities.PLANE_FIGHTER_LIGHT, ctx -> new PlaneRenderer<>(ctx, com.ballisticops.vehicle.PlaneType.FIGHTER_LIGHT));
        registerGeoEntity(ModEntities.PLANE_FIGHTER_MID, ctx -> new PlaneRenderer<>(ctx, com.ballisticops.vehicle.PlaneType.FIGHTER_MID));
        registerGeoEntity(ModEntities.PLANE_FIGHTER_HEAVY, ctx -> new PlaneRenderer<>(ctx, com.ballisticops.vehicle.PlaneType.FIGHTER_HEAVY));
        registerGeoEntity(ModEntities.BOMB, ctx -> new BombRenderer<>(ctx));
        com.ballisticops.vehicle.PlaneEntity.CLIENT = PlaneClient.INSTANCE;
        com.ballisticops.missile.BombEntity.CLIENT_TICK = PlaneClient::bombTick;
        net.minecraft.client.option.KeyBinding.Category keys = net.minecraft.client.option.KeyBinding.Category.create(BallisticOps.id("main"));
        PlaneClient.freeLook = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new net.minecraft.client.option.KeyBinding("key.ballisticops.free_look", org.lwjgl.glfw.GLFW.GLFW_KEY_C, keys));
        PlaneClient.flightMode = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new net.minecraft.client.option.KeyBinding("key.ballisticops.flight_mode", org.lwjgl.glfw.GLFW.GLFW_KEY_V, keys));
        FlakClient.autoFuseKey = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new net.minecraft.client.option.KeyBinding("key.ballisticops.auto_fuse", org.lwjgl.glfw.GLFW.GLFW_KEY_R, keys));
        com.ballisticops.block.FlakBlockEntity.SHOT_FX = FlakClient::shellTracer;

        ParticleFactoryRegistry particles = ParticleFactoryRegistry.getInstance();
        particles.register(ModParticles.SMOKE_DARK, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.SMOKE_DARK));
        particles.register(ModParticles.SMOKE_LIGHT, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.SMOKE_LIGHT));
        particles.register(ModParticles.DUST_CLOUD, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.DUST_CLOUD));
        particles.register(ModParticles.FLAME_BIG, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.FLAME_BIG));
        particles.register(ModParticles.SPLASH, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.SPLASH));
        particles.register(ModParticles.SPARK, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.SPARK));
        particles.register(ModParticles.SHOCKWAVE, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.SHOCKWAVE));
        particles.register(ModParticles.FALLOUT, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.FALLOUT));
        particles.register(ModParticles.CONTRAIL, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.CONTRAIL));
        particles.register(ModParticles.FAR_GLOW, sprites -> {
            PlaneClient.glowSprites = sprites;
            return new MegaParticle.Factory(sprites, MegaParticle.Style.FAR_GLOW);
        });
        particles.register(ModParticles.FAR_TRAIL, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.FAR_TRAIL));
        particles.register(ModParticles.TRAIL, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.TRAIL));
        particles.register(ModParticles.MACH_DIAMOND, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.MACH_DIAMOND));
        particles.register(ModParticles.VAPOR, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.VAPOR));
        particles.register(ModParticles.TRAIL_BIG, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.TRAIL_BIG));
        particles.register(ModParticles.FIREBALL, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.FIREBALL));
        particles.register(ModParticles.EMBER_SMOKE, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.EMBER_SMOKE));
        particles.register(ModParticles.STREAK, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.STREAK));
        particles.register(ModParticles.STREAK_TAIL, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.STREAK_TAIL));
        particles.register(ModParticles.TRAIL_BROWN, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.TRAIL_BROWN));
        particles.register(ModParticles.TRAIL_THIN, sprites -> new MegaParticle.Factory(sprites, MegaParticle.Style.TRAIL_THIN));
        particles.register(ModParticles.TRAIL_WISP, sprites -> {
            com.ballisticops.client.particle.TrailParticle.sprites = sprites;
            return new MegaParticle.Factory(sprites, MegaParticle.Style.TRAIL);
        });
        particles.register(ModParticles.BLAST_SMOKE, sprites -> {
            ExplosionCloud.sprites = sprites;
            return new MegaParticle.Factory(sprites, MegaParticle.Style.SMOKE_DARK);
        });

        HandledScreens.register(ModScreenHandlers.ASSEMBLY, AssemblyScreen::new);

        ClientPlayNetworking.registerGlobalReceiver(LaptopDataPayload.ID, (payload, context) -> context.client().execute(() -> {
            MinecraftClient client = context.client();
            if (client.currentScreen instanceof LaptopScreen screen && screen.getLaptopPos().equals(payload.laptop())) {
                screen.update(payload);
            } else if (payload.open()) {
                client.setScreen(new LaptopScreen(payload));
            }
        }));
        ClientPlayNetworking.registerGlobalReceiver(RadarDataPayload.ID, (payload, context) -> context.client().execute(() -> {
            MinecraftClient client = context.client();
            if (client.currentScreen instanceof RadarScreen screen && screen.getRadarPos().equals(payload.pos())) {
                screen.update(payload);
            } else if (payload.open()) {
                client.setScreen(new RadarScreen(payload));
            }
        }));
        ClientPlayNetworking.registerGlobalReceiver(com.ballisticops.network.TruckDataPayload.ID, (payload, context) -> context.client().execute(() -> {
            MinecraftClient client = context.client();
            if (client.currentScreen instanceof TruckScreen screen && screen.entityId() == payload.entityId()) {
                screen.update(payload);
            } else if (payload.open()) {
                client.setScreen(new TruckScreen(payload));
            }
        }));
        ClientPlayNetworking.registerGlobalReceiver(ShakePayload.ID,
                (payload, context) -> context.client().execute(() -> CameraShake.add(payload.intensity(), payload.duration())));
        ClientPlayNetworking.registerGlobalReceiver(FlashPayload.ID,
                (payload, context) -> context.client().execute(() -> FlashOverlay.trigger(payload.intensity(), payload.hold(), payload.fade())));
        ClientPlayNetworking.registerGlobalReceiver(com.ballisticops.network.ExplosionCloudPayload.ID,
                (payload, context) -> context.client().execute(() -> ExplosionCloud.start(payload.x(), payload.y(), payload.z(),
                        payload.tier(), payload.seed())));
        ClientPlayNetworking.registerGlobalReceiver(com.ballisticops.network.EmpPayload.ID,
                (payload, context) -> context.client().execute(() -> EmpOverlay.trigger(payload.ticks())));
        ClientPlayNetworking.registerGlobalReceiver(MissileTrackPayload.ID,
                (payload, context) -> context.client().execute(() -> FarMissiles.update(payload)));
        ClientPlayNetworking.registerGlobalReceiver(com.ballisticops.network.PlaneTrackPayload.ID,
                (payload, context) -> context.client().execute(() -> FarPlanes.update(payload)));
        ClientPlayNetworking.registerGlobalReceiver(WarningPayload.ID,
                (payload, context) -> context.client().execute(() -> WarningHud.show(payload.eta(), payload.label())));
        ClientPlayNetworking.registerGlobalReceiver(WindPayload.ID,
                (payload, context) -> context.client().execute(() -> ClientWind.set(payload.x(), payload.z())));
        ClientPlayNetworking.registerGlobalReceiver(EarPayload.ID,
                (payload, context) -> context.client().execute(() -> Deafen.trigger(payload.strength(), payload.ticks())));
        ClientPlayNetworking.registerGlobalReceiver(ReconPayload.ID, (payload, context) -> context.client().execute(() -> {
            if (context.client().currentScreen instanceof LaptopScreen screen) screen.onRecon(payload);
        }));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            CameraShake.tick(client);
            CameraController.tick(client);
            FlashOverlay.tick(client);
            EmpOverlay.tick(client);
            MapCache.tick(client);
            ClientMissileFx.tick(client);
            ExplosionCloud.tick(client);
            VehicleCamera.tick(client);
            PlaneClient.tickStick(client);
            FarPlanes.tick(client);
            FlakClient.tick(client);
            Deafen.tick(client);
            WarningHud.tick(client);
        });

        HudElementRegistry.addLast(BallisticOps.id("overlay"), (context, tickCounter) -> {
            CameraController.renderHud(context);
            WarningHud.render(context);
            PlaneHud.render(context);
            FlakHud.render(context);
            FlashOverlay.render(context);
            EmpOverlay.render(context);
        });

        // 0.6: in free flight the chase camera has its own gunsight / nose marker, the vanilla crosshair would lie
        HudElementRegistry.replaceElement(net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.CROSSHAIR,
                original -> (context, tickCounter) -> {
                    if (PlaneClient.hidesCrosshair() || FlakClient.manned(net.minecraft.client.MinecraftClient.getInstance()) != null) return;
                    original.render(context, tickCounter);
                });

        // Missile data in the item tooltip.
        ItemTooltipCallback.EVENT.register((stack, tooltipContext, tooltipType, lines) -> {
            if (stack.getItem() instanceof com.ballisticops.item.MissileItem mi) MissileInfo.append(mi.tier, lines);
            RangeInfo.append(stack, lines);
            if (stack.getItem() instanceof com.ballisticops.item.BombItem bi) {
                lines.add(net.minecraft.text.Text.literal(bi.bomb.kg + " kg  -  blast like the " + bi.bomb.tier.shortName)
                        .formatted(net.minecraft.util.Formatting.GRAY));
                lines.add(net.minecraft.text.Text.literal(bi.bomb.description).formatted(net.minecraft.util.Formatting.GOLD));
                lines.add(net.minecraft.text.Text.literal("Radars and interceptors can't see bombs").formatted(net.minecraft.util.Formatting.DARK_AQUA));
            }
            if (stack.getItem() instanceof com.ballisticops.item.PlaneItem pi) {
                lines.add(net.minecraft.text.Text.literal("Bomb load: " + pi.type.capacityKg + " kg (" + pi.type.maxBombs + " bombs max), "
                        + pi.type.seats.length + " seats").formatted(net.minecraft.util.Formatting.GRAY));
                lines.add(net.minecraft.text.Text.literal("Mouse aims the plane, W/S throttle, Space drops bombs, C looks around")
                        .formatted(net.minecraft.util.Formatting.DARK_GRAY));
            }
        });
        // Flight sounds are started by ClientMissileFx (they follow the missile even beyond render distance).
        // Tell the server whether Sound Physics Remastered is installed, so it can place long-range sounds for it.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(FarPlanes::clear));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (ClientPlayNetworking.canSend(ClientInfoPayload.ID)) {
                ClientPlayNetworking.send(new ClientInfoPayload(FabricLoader.getInstance().isModLoaded("sound_physics_remastered")));
            }
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerGeoEntity(net.minecraft.entity.EntityType type,
                                          net.minecraft.client.render.entity.EntityRendererFactory factory) {
        EntityRendererRegistry.register(type, factory);
    }

    /** GeckoLib renderers are generic over their render state, so register them the raw way (as GeckoLib's examples do). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerGeoBlock(net.minecraft.block.entity.BlockEntityType type,
                                         net.minecraft.client.render.block.entity.BlockEntityRendererFactory factory) {
        net.minecraft.client.render.block.entity.BlockEntityRendererFactories.register(type, factory);
    }
}
