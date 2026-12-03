package com.ballisticops;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Server / world options, in config/ballisticops-server.properties (0.6):
 *
 * block_damage = 0..5, how much the explosions break:
 *   0 none        - explosions, damage and effects, but every block stays intact
 *   1 superficial - only fragile things break: glass, panes, leaves, plants
 *   2 light       - small craters (35% size), debris
 *   3 medium      - craters at 55%, fires
 *   4 heavy       - craters at 78%
 *   5 full        - full-size craters (default)
 * Old files with true/false still work (true = 5, false = 0). Admins can change it live with
 * /ballisticops damage <0-5>.
 */
public final class ServerConfig {
    public static final String[] LEVEL_NAMES = {"none", "superficial", "light", "medium", "heavy", "full"};
    private static final double[] CRATER_SCALE = {0.0, 0.0, 0.35, 0.55, 0.78, 1.0};
    private static int damageLevel = 5;

    private ServerConfig() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("ballisticops-server.properties");
    }

    public static void load() {
        Path file = file();
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            } catch (IOException e) {
                BallisticOps.LOGGER.warn("Could not read {}", file, e);
            }
        }
        String v = p.getProperty("block_damage", "5").trim().toLowerCase();
        if (v.equals("true")) damageLevel = 5;
        else if (v.equals("false")) damageLevel = 0;
        else {
            try {
                damageLevel = Math.max(0, Math.min(5, Integer.parseInt(v)));
            } catch (NumberFormatException e) {
                damageLevel = 5;
            }
        }
        save();
    }

    private static void save() {
        Path file = file();
        Properties p = new Properties();
        p.setProperty("block_damage", String.valueOf(damageLevel));
        try (Writer w = Files.newBufferedWriter(file)) {
            p.store(w, "Ballistic Ops server options. block_damage: 0 none, 1 superficial (glass, leaves), 2 light craters, "
                    + "3 medium craters + fires, 4 heavy craters, 5 full destruction (default).");
        } catch (IOException e) {
            BallisticOps.LOGGER.warn("Could not write {}", file, e);
        }
    }

    public static void setDamageLevel(int level) {
        damageLevel = Math.max(0, Math.min(5, level));
        save();
    }

    public static int damageLevel() {
        return damageLevel;
    }

    /** Craters, debris and breaking through walls (level 2+). */
    public static boolean blockDamage() {
        return damageLevel >= 2;
    }

    /** Glass, panes, leaves and plants (level 1+). */
    public static boolean fragileDamage() {
        return damageLevel >= 1;
    }

    /** Fires, napalm and burnt ground (level 3+). */
    public static boolean fires() {
        return damageLevel >= 3;
    }

    /** Size of the craters compared to full destruction. */
    public static double craterScale() {
        return CRATER_SCALE[damageLevel];
    }
}
