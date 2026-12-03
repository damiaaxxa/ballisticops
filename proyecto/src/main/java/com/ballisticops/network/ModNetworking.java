package com.ballisticops.network;

import com.ballisticops.util.SoundCompat;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public final class ModNetworking {
    private ModNetworking() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(LaptopDataPayload.ID, LaptopDataPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ShakePayload.ID, ShakePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(FlashPayload.ID, FlashPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(EmpPayload.ID, EmpPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RadarDataPayload.ID, RadarDataPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MissileTrackPayload.ID, MissileTrackPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(WarningPayload.ID, WarningPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(WindPayload.ID, WindPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(EarPayload.ID, EarPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ReconPayload.ID, ReconPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(LaptopActionPayload.ID, LaptopActionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RadarActionPayload.ID, RadarActionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ClientInfoPayload.ID, ClientInfoPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(TruckActionPayload.ID, TruckActionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TruckDataPayload.ID, TruckDataPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PlaneControlPayload.ID, PlaneControlPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(FlakControlPayload.ID, FlakControlPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ExplosionCloudPayload.ID, ExplosionCloudPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PlaneTrackPayload.ID, PlaneTrackPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(LaptopActionPayload.ID,
                (payload, context) -> context.server().execute(() -> LaptopService.handle(payload, context.player())));
        ServerPlayNetworking.registerGlobalReceiver(RadarActionPayload.ID,
                (payload, context) -> context.server().execute(() -> RadarService.handle(payload, context.player())));
        ServerPlayNetworking.registerGlobalReceiver(ClientInfoPayload.ID,
                (payload, context) -> context.server().execute(() -> SoundCompat.set(context.player(), payload.soundPhysics())));
        ServerPlayNetworking.registerGlobalReceiver(TruckActionPayload.ID, (payload, context) -> context.server().execute(() -> {
            if (context.player().getEntityWorld().getEntityById(payload.entityId()) instanceof com.ballisticops.vehicle.LauncherTruckEntity truck) {
                truck.handle(context.player(), payload.action(), payload.x(), payload.z());
            }
        }));
        ServerPlayNetworking.registerGlobalReceiver(PlaneControlPayload.ID, (payload, context) -> context.server().execute(() -> {
            if (context.player().getEntityWorld().getEntityById(payload.entityId()) instanceof com.ballisticops.vehicle.PlaneEntity plane) {
                plane.applyControl(context.player(), payload.throttle(), payload.roll(), payload.speed(), payload.flags(), payload.crashSpeed(),
                        new org.joml.Quaternionf(payload.qx(), payload.qy(), payload.qz(), payload.qw()));
            }
        }));
        ServerPlayNetworking.registerGlobalReceiver(FlakControlPayload.ID, (payload, context) -> context.server().execute(() -> {
            if (context.player().getEntityWorld().getBlockEntity(payload.pos()) instanceof com.ballisticops.block.FlakBlockEntity flak) {
                flak.control(context.player(), payload.trigger(), payload.fuse());
            }
        }));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SoundCompat.forget(handler.player.getUuid()));
    }
}
