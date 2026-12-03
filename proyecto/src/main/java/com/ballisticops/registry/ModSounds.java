package com.ballisticops.registry;

import com.ballisticops.BallisticOps;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public final class ModSounds {
    public static final RegistryEntry.Reference<SoundEvent> EXPLOSION_NEAR = register("explosion_near");
    public static final RegistryEntry.Reference<SoundEvent> EXPLOSION_HUGE = register("explosion_huge");
    public static final RegistryEntry.Reference<SoundEvent> EXPLOSION_FAR = register("explosion_far");
    public static final RegistryEntry.Reference<SoundEvent> DEBRIS = register("debris");
    public static final RegistryEntry.Reference<SoundEvent> TINNITUS = register("tinnitus");
    public static final RegistryEntry.Reference<SoundEvent> ROCKET_LOOP = register("rocket_loop");
    public static final RegistryEntry.Reference<SoundEvent> LAUNCH_IGNITION = register("launch_ignition");
    public static final RegistryEntry.Reference<SoundEvent> COUNTDOWN_BEEP = register("countdown_beep");
    public static final RegistryEntry.Reference<SoundEvent> COUNTDOWN_FINAL = register("countdown_final");
    public static final RegistryEntry.Reference<SoundEvent> ALARM = register("alarm");
    public static final RegistryEntry.Reference<SoundEvent> STEAM_HISS = register("steam_hiss");
    public static final RegistryEntry.Reference<SoundEvent> INCOMING = register("incoming");
    public static final RegistryEntry.Reference<SoundEvent> LAPTOP_BOOT = register("laptop_boot");
    public static final RegistryEntry.Reference<SoundEvent> MISSILE_LOAD = register("missile_load");
    public static final RegistryEntry.Reference<SoundEvent> LINK_BEEP = register("link_beep");
    public static final RegistryEntry.Reference<SoundEvent> SIREN = register("siren");
    public static final RegistryEntry.Reference<SoundEvent> VOICE_MALE = register("voice_male");
    public static final RegistryEntry.Reference<SoundEvent> VOICE_FEMALE = register("voice_female");
    public static final RegistryEntry.Reference<SoundEvent> VOICE_NEUTRAL = register("voice_neutral");
    public static final RegistryEntry.Reference<SoundEvent> RADAR_PING = register("radar_ping");
    public static final RegistryEntry.Reference<SoundEvent> INTERCEPTOR_LAUNCH = register("interceptor_launch");
    public static final RegistryEntry.Reference<SoundEvent> INTERCEPT_BOOM = register("intercept_boom");
    public static final RegistryEntry.Reference<SoundEvent> BOMBLET = register("bomblet");
    public static final RegistryEntry.Reference<SoundEvent> CLUSTER_BURST = register("cluster_burst");
    public static final RegistryEntry.Reference<SoundEvent> PENETRATE = register("penetrate");
    public static final RegistryEntry.Reference<SoundEvent> NAPALM_ROAR = register("napalm_roar");
    public static final RegistryEntry.Reference<SoundEvent> SPLASH_BIG = register("splash_big");
    public static final RegistryEntry.Reference<SoundEvent> UNDERWATER_BOOM = register("underwater_boom");
    public static final RegistryEntry.Reference<SoundEvent> ASSEMBLY = register("assembly");
    public static final RegistryEntry.Reference<SoundEvent> CAMERA_STATIC = register("camera_static");
    public static final RegistryEntry.Reference<SoundEvent> EXPLOSION_MUFFLED = register("explosion_muffled");
    public static final RegistryEntry.Reference<SoundEvent> AFTERSHOCK = register("aftershock");
    public static final RegistryEntry.Reference<SoundEvent> CREAK = register("creak");
    public static final RegistryEntry.Reference<SoundEvent> SONIC_CRACK = register("sonic_crack");
    public static final RegistryEntry.Reference<SoundEvent> ENGINE_FAIL = register("engine_fail");
    public static final RegistryEntry.Reference<SoundEvent> STAGE_SEP = register("stage_sep");
    public static final RegistryEntry.Reference<SoundEvent> STAGE_CRASH = register("stage_crash");
    public static final RegistryEntry.Reference<SoundEvent> ENGINE_SPOOL = register("engine_spool");
    public static final RegistryEntry.Reference<SoundEvent> LIFTOFF_ROAR = register("liftoff_roar");
    public static final RegistryEntry.Reference<SoundEvent> JET_LOOP = register("jet_loop");
    public static final RegistryEntry.Reference<SoundEvent> JAMMER_HUM = register("jammer_hum");
    public static final RegistryEntry.Reference<SoundEvent> FUEL_PUMP = register("fuel_pump");
    public static final RegistryEntry.Reference<SoundEvent> HATCH_OPEN = register("hatch_open");
    // 0.4: realistic flight / launch sounds
    public static final RegistryEntry.Reference<SoundEvent> ROCKET_FAR = register("rocket_far");
    public static final RegistryEntry.Reference<SoundEvent> SONIC_BOOM = register("sonic_boom");
    public static final RegistryEntry.Reference<SoundEvent> FLYBY_WHOOSH = register("flyby_whoosh");
    public static final RegistryEntry.Reference<SoundEvent> PAD_RELAY = register("pad_relay");
    public static final RegistryEntry.Reference<SoundEvent> HYDRAULICS = register("hydraulics");
    public static final RegistryEntry.Reference<SoundEvent> VAPOR_VENT = register("vapor_vent");
    // 0.4.1
    public static final RegistryEntry.Reference<SoundEvent> BOOSTER_KICK = register("booster_kick");
    public static final RegistryEntry.Reference<SoundEvent> HYPER_IMPACT = register("hyper_impact");
    // 0.5
    public static final RegistryEntry.Reference<SoundEvent> SHRAPNEL = register("shrapnel");
    public static final RegistryEntry.Reference<SoundEvent> EMP_BURST = register("emp_burst");
    // 0.5 air war
    public static final RegistryEntry.Reference<SoundEvent> PROP_ENGINE = register("prop_engine");
    public static final RegistryEntry.Reference<SoundEvent> PROP_ENGINE_FAR = register("prop_engine_far");
    public static final RegistryEntry.Reference<SoundEvent> BOMB_WHISTLE = register("bomb_whistle");
    public static final RegistryEntry.Reference<SoundEvent> DIVE_SIREN = register("dive_siren");
    public static final RegistryEntry.Reference<SoundEvent> BOMB_RELEASE = register("bomb_release");
    public static final RegistryEntry.Reference<SoundEvent> FLAK_FIRE = register("flak_fire");
    public static final RegistryEntry.Reference<SoundEvent> FLAK_BURST = register("flak_burst");
    public static final RegistryEntry.Reference<SoundEvent> COCKPIT_WIND = register("cockpit_wind");
    // 0.5 patch: explosions heard from very far away
    public static final RegistryEntry.Reference<SoundEvent> EXPLOSION_DISTANT = register("explosion_distant");
    public static final RegistryEntry.Reference<SoundEvent> EXPLOSION_VERY_FAR = register("explosion_very_far");
    // 0.6 fighters
    public static final RegistryEntry.Reference<SoundEvent> GUN_FIRE = register("gun_fire");
    public static final RegistryEntry.Reference<SoundEvent> GUN_FAR = register("gun_far");
    public static final RegistryEntry.Reference<SoundEvent> GUN_OVERHEAT = register("gun_overheat");
    public static final RegistryEntry.Reference<SoundEvent> BULLET_HIT = register("bullet_hit");
    // 0.6 radars
    public static final RegistryEntry.Reference<SoundEvent> SIREN_FAR = register("siren_far");
    public static final RegistryEntry.Reference<SoundEvent> RADIO_SQUELCH = register("radio_squelch");
    public static final RegistryEntry.Reference<SoundEvent> HATCH_MACHINE = register("hatch_machine");
    public static final RegistryEntry.Reference<SoundEvent> HATCH_MACHINE_CLOSE = register("hatch_machine_close");
    /** Radar voice lines: [language][voice][line] (language 0 = English, 1 = Spanish; voice male / female / neutral). */
    public static final String[] RADAR_LANGS = {"en", "es"};
    public static final String[] RADAR_VOICES = {"male", "female", "neutral"};
    public static final String[] RADAR_LINES = {"detected", "launch", "impact30", "impact20", "impact10", "n5", "n4", "n3", "n2", "n1",
            "intercepted", "clear", "seq", "hatch", "liftoff", "abort"};
    @SuppressWarnings("unchecked")
    private static final RegistryEntry.Reference<SoundEvent>[][][] RADAR = new RegistryEntry.Reference[2][3][RADAR_LINES.length];

    static {
        for (int l = 0; l < 2; l++) {
            for (int v = 0; v < 3; v++) {
                for (int i = 0; i < RADAR_LINES.length; i++) {
                    RADAR[l][v][i] = register("radar_" + RADAR_LANGS[l] + "_" + RADAR_VOICES[v] + "_" + RADAR_LINES[i]);
                }
            }
        }
    }

    public static RegistryEntry<SoundEvent> radarLine(int lang, int voice, int line) {
        return RADAR[Math.floorMod(lang, 2)][Math.floorMod(voice, 3)][Math.floorMod(line, RADAR_LINES.length)];
    }

    private ModSounds() {
    }

    private static RegistryEntry.Reference<SoundEvent> register(String name) {
        Identifier id = BallisticOps.id(name);
        return Registry.registerReference(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static RegistryEntry<SoundEvent> voice(int index) {
        return switch (index) {
            case 1 -> VOICE_FEMALE;
            case 2 -> VOICE_NEUTRAL;
            default -> VOICE_MALE;
        };
    }

    public static void init() {
    }
}
