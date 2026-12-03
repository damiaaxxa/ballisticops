package com.ballisticops;

import com.ballisticops.missile.ImpactManager;
import com.ballisticops.network.ModNetworking;
import com.ballisticops.registry.ModBlockEntities;
import com.ballisticops.registry.ModBlocks;
import com.ballisticops.registry.ModComponents;
import com.ballisticops.registry.ModEntities;
import com.ballisticops.registry.ModItems;
import com.ballisticops.registry.ModParticles;
import com.ballisticops.registry.ModScreenHandlers;
import com.ballisticops.registry.ModSounds;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BallisticOps implements ModInitializer {
    public static final String MOD_ID = "ballisticops";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(net.minecraft.server.command.CommandManager.literal("ballisticops")
                        .requires(net.minecraft.server.command.CommandManager.requirePermissionLevel(
                                net.minecraft.server.command.CommandManager.GAMEMASTERS_CHECK))
                        .then(net.minecraft.server.command.CommandManager.literal("damage")
                                .executes(ctx -> {
                                    int lv = ServerConfig.damageLevel();
                                    ctx.getSource().sendFeedback(() -> net.minecraft.text.Text.literal("Block damage: " + lv + " ("
                                            + ServerConfig.LEVEL_NAMES[lv] + "). Use /ballisticops damage <0-5>"), false);
                                    return lv;
                                })
                                .then(net.minecraft.server.command.CommandManager.argument("level",
                                                com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 5))
                                        .executes(ctx -> {
                                            int lv = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "level");
                                            ServerConfig.setDamageLevel(lv);
                                            ctx.getSource().sendFeedback(() -> net.minecraft.text.Text.literal("Block damage set to " + lv
                                                    + " (" + ServerConfig.LEVEL_NAMES[lv] + ")"), true);
                                            return lv;
                                        })))));
        ServerConfig.load();
        ModSounds.init();
        ModParticles.init();
        ModComponents.init();
        ModBlocks.init();
        ModItems.init();
        ModBlockEntities.init();
        ModEntities.init();
        ModScreenHandlers.init();
        ModNetworking.init();

        ServerTickEvents.END_WORLD_TICK.register(ImpactManager::tick);
        ServerTickEvents.END_WORLD_TICK.register(com.ballisticops.missile.MissileKeeper::tick);
        ServerTickEvents.END_WORLD_TICK.register(com.ballisticops.vehicle.Bullets::tick);
        ServerTickEvents.END_WORLD_TICK.register(com.ballisticops.util.TempLights::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(com.ballisticops.util.TempLights::clearAll);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ImpactManager.clear();
            com.ballisticops.missile.MissileKeeper.clear();
            com.ballisticops.vehicle.Bullets.clear();
            com.ballisticops.block.Jamming.clear();
            com.ballisticops.missile.Emp.clear();
        });
        LOGGER.info("Ballistic Ops {} loaded", net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?"));
    }
}
