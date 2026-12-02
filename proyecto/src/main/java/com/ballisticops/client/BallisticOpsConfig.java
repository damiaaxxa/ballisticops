package com.ballisticops.client;

import com.ballisticops.BallisticOps;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Client options, in config/ballisticops-client.properties:
 * particle_density (0.25 - 2.0) for smoke trails and clouds, camera_shake (0 - 2) to tone the shaking down.
 */
public final class BallisticOpsConfig {
    private static float particleDensity = 1.0f;
    private static float cameraShake = 1.0f;

    private BallisticOpsConfig() {
    }

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("ballisticops-client.properties");
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            } catch (IOException e) {
                BallisticOps.LOGGER.warn("Could not read {}", file, e);
            }
        }
        particleDensity = read(p, "particle_density", 1.0f, 0.25f, 2.0f);
        cameraShake = read(p, "camera_shake", 1.0f, 0.0f, 2.0f);
        p.setProperty("particle_density", String.valueOf(particleDensity));
        p.setProperty("camera_shake", String.valueOf(cameraShake));
        try (Writer w = Files.newBufferedWriter(file)) {
            p.store(w, "Ballistic Ops client options. particle_density: 0.25 (fast) to 2.0 (very dense smoke). "
                    + "camera_shake: 0 (off) to 2.0.");
        } catch (IOException e) {
            BallisticOps.LOGGER.warn("Could not write {}", file, e);
        }
    }

    private static float read(Properties p, String key, float def, float min, float max) {
        try {
            float v = Float.parseFloat(p.getProperty(key, String.valueOf(def)).trim());
            return Math.max(min, Math.min(max, v));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Multiplier for the distance between trail puffs (smaller = denser). */
    public static double trailSpacing() {
        return 1.0 / particleDensity;
    }

    public static float shake() {
        return cameraShake;
    }
}
