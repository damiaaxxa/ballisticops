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
        ServerTickEvents.END_WORLD_TICK.register(com.ballisticops.util.TempLights::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(com.ballisticops.util.TempLights::clearAll);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ImpactManager.clear();
            com.ballisticops.missile.MissileKeeper.clear();
            com.ballisticops.block.Jamming.clear();
            com.ballisticops.missile.Emp.clear();
        });
        LOGGER.info("Ballistic Ops {} loaded", net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?"));
    }
}
