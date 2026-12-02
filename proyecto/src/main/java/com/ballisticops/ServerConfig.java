package com.ballisticops;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Server / world options, in config/ballisticops-server.properties:
 * block_damage=false keeps the explosions, damage and effects but leaves every block intact
 * (no craters, broken glass, debris or fires) - handy on servers and in builds you want to keep.
 */
public final class ServerConfig {
    private static boolean blockDamage = true;

    private ServerConfig() {
    }

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("ballisticops-server.properties");
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            } catch (IOException e) {
                BallisticOps.LOGGER.warn("Could not read {}", file, e);
            }
        }
        blockDamage = !"false".equalsIgnoreCase(p.getProperty("block_damage", "true").trim());
        p.setProperty("block_damage", String.valueOf(blockDamage));
        try (Writer w = Files.newBufferedWriter(file)) {
            p.store(w, "Ballistic Ops server options. block_damage: true = craters, debris, broken glass and fires; "
                    + "false = explosions leave every block intact.");
        } catch (IOException e) {
            BallisticOps.LOGGER.warn("Could not write {}", file, e);
        }
    }

    public static boolean blockDamage() {
        return blockDamage;
    }
}
