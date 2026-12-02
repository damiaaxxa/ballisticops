package com.ballisticops.registry;

import com.ballisticops.BallisticOps;
import com.ballisticops.screen.AssemblyScreenHandler;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;

public final class ModScreenHandlers {
    public static final ScreenHandlerType<AssemblyScreenHandler> ASSEMBLY = Registry.register(Registries.SCREEN_HANDLER,
            BallisticOps.id("assembly_table"),
            new ScreenHandlerType<>(AssemblyScreenHandler::new, FeatureFlags.VANILLA_FEATURES));

    private ModScreenHandlers() {
    }

    public static void init() {
    }
}
