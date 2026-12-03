package com.ballisticops.client;

import com.ballisticops.missile.MissileTier;
import com.ballisticops.network.LaptopActionPayload;
import com.ballisticops.network.LaptopDataPayload;
import com.ballisticops.network.PadInfo;
import com.ballisticops.network.RadarInfo;
import com.ballisticops.network.ReconPayload;
import com.ballisticops.missile.MissileEntity;
import com.ballisticops.registry.ModItems;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * "BallisticOS": a laptop drawn on top of the game world (no dark background, the world stays visible).
 * Everything is drawn by hand; invisible vanilla buttons are used only as click areas.
 */
public class LaptopScreen extends Screen {
    /** Mod version from fabric.mod.json (e.g. "0.4.1-beta" -> shown as "v0.4.1 beta"). */
    private static final String MOD_VERSION = net.fabricmc.loader.api.FabricLoader.getInstance()
            .getModContainer(com.ballisticops.BallisticOps.MOD_ID)
            .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?").replace('-', ' ');
    private static final int APP_DESKTOP = 0;
    private static final int APP_MISSILES = 1;
    private static final int APP_MAP = 2;
    private static final int APP_RADAR = 3;
    private static final int APP_CAMERA = 4;
    private static final int APP_NETWORK = 5;
    private static final int APP_MANUAL = 6;
    private static final int APP_RECON = 7;
    private static final String[] APP_NAMES = {"Desktop", "Missile Command", "Tactical Map", "Radar Control", "Missile Cam", "Network",
            "Field Manual", "Satellite Recon"};
    /** Desktop icons in order: app id (0 = shut down). */
    private static final int[] ICON_APPS = {APP_MISSILES, APP_MAP, APP_RADAR, APP_CAMERA, APP_RECON, APP_NETWORK, APP_MANUAL, 0};
    private static final String[] ICON_LABELS = {"Missiles", "Map", "Radar", "Missile Cam", "Recon", "Network", "Manual", "Shut down"};
    private static final int[] DELAYS = {0, 5, 10, 30, 60};
    private static final int TASKBAR = 14;
    private static final int BOOT_TICKS = 28;
    private static final int CELL = 3;
    private static final int[] ZOOMS = {1, 2, 4, 8, 16};

    private static final String[][] MANUAL = {
            {"GETTING STARTED",
                    "1. Build missiles at the Assembly Table.",
                    "2. Place a Launch Pad on a flat 5x5 area and",
                    "   a filled Fuel Tank next to it.",
                    "3. Right-click the pad with the missile.",
                    "4. Link pad and Laptop with the Signal Linker.",
                    "5. Missiles: X / Y / Z, LOCK TARGET, LAUNCH x2."},
            {"PAYLOADS (MAX RANGE)",
                    "MK1  light ballistic         1500 m",
                    "MK2  ballistic, 2 stages     3000 m",
                    "MK3  heavy, 2 stages         8000 m",
                    "CRS  cruise, flies low       5000 m",
                    "CLU  cluster bomblets        1800 m",
                    "PRF  perforator (digs in)    2500 m",
                    "NPM  napalm firestorm        2000 m"},
            {"FUEL, SILOS, SALVOS",
                    "Fill Fuel Tanks with Rocket Fuel Canisters.",
                    "The pad fuels each missile (MK3 takes 40 s).",
                    "Launch: 10 s countdown with voice, steam,",
                    "igniter sparks; clamps and umbilical let go.",
                    "DELAY schedules a launch, SALVO fires every",
                    "ready pad one after another."},
            {"BLAST HATCHES & SILOS",
                    "Blast Hatches come in 1x1 up to 5x5.",
                    "Open: redstone signal or right click.",
                    "A 5x5 hatch over a Launch Pad (anywhere up",
                    "its shaft) is the SILO DOOR: it splits in",
                    "two and opens by itself at each launch",
                    "(5 s of machinery), then closes again."},
            {"TACTICAL MAP",
                    "Shows the terrain you have explored nearby.",
                    "MODE TARGET: click the map to set the target.",
                    "MODE ROUTE: click to add waypoints (max 8).",
                    "Route around enemy radars. The red ring",
                    "marks the predicted impact of your missile."},
            {"RADAR & DEFENSE",
                    "Range: MK1 600 - MK2 1000 - MK3 1500 -",
                    "MK4 2200 - MK5 3000 m. Hills hide missiles.",
                    "Cruise/supersonic show up late, no alarm.",
                    "MK4/MK5 also warn of launches far away.",
                    "Jammers blind radars nearby. Link Sirens",
                    "and Interceptors with the Signal Linker."},
            {"RADAR ALERTS",
                    "Voice: missile detected, impact in 30/20/10",
                    "s, 5-4-3-2-1, intercepted, all clear. Heard",
                    "200 m around the radar and its sirens, in",
                    "your game language (English / Spanish).",
                    "Settings: own missiles, near base only,",
                    "voice, sirens. Field Radio: hear it anywhere."},
            {"INTERCEPTORS",
                    "They only fire at what a linked radar sees,",
                    "up to 1/4 of its range (150 - 750 m).",
                    "Better radar, better aim: MK1 55%, MK2 65%,",
                    "MK3 75%, MK4 85%, MK5 92% per interceptor.",
                    "Turn the radar off to open a corridor for",
                    "your own missiles. Bunkers stop the blast."},
            {"AIRCRAFT",
                    "Bombers: dive, medium, heavy. Fighters:",
                    "light, escort, fighter-bomber (2 bombs).",
                    "Mouse = stick (loops, rolls). V: mouse aim.",
                    "W/S throttle, A/D rudder, Ctrl flaps/brakes,",
                    "Space bombs, Click guns, C look around.",
                    "Guns overheat; land and stop to rearm."},
            {"FLAK GUN",
                    "Right-click to man it, Shift to leave.",
                    "Aim with the mouse, fire with left click.",
                    "The rangefinder locks the plane nearest",
                    "the sight: aim at LEAD, shells burst at the",
                    "fuse range. R: auto/manual fuse (wheel).",
                    "Right mouse: zoom."},
            {"SERVER: BLOCK DAMAGE",
                    "Admins: /ballisticops damage 0..5",
                    "0 none, 1 superficial (glass, leaves),",
                    "2 light, 3 medium (+fires), 4 heavy,",
                    "5 full craters. Saved in",
                    "config/ballisticops-server.properties.",
                    "Item tooltips show every device's range."},
            {"CAMERA & RECON",
                    "Missile Cam shows the live view while the",
                    "missile is in range, then telemetry data.",
                    "Sneak (SHIFT) to exit the camera.",
                    "Satellite Recon: before / after images of",
                    "the last strike of each pad."},
            {"ABOUT BALLISTIC OPS",
                    "Ballistic Ops 0.6 for Fabric 1.21.11.",
                    "Models: GeckoLib. Sounds: synthesized.",
                    "Radar voices: Piper TTS (rhasspy).",
                    "Works with Sodium, Iris, Voxy and",
                    "Sound Physics Remastered.",
                    "Next: bases, war between teams, crafting."}
    };

    private record Hit(int x, int y, int w, int h, String id) {
        boolean contains(int mx, int my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    private final BlockPos laptopPos;
    private List<PadInfo> pads;
    private List<RadarInfo> radars;
    private List<com.ballisticops.network.RadarBlip> blips;
    private List<BlockPos> history;
    private final Map<BlockPos, String> drafts = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private int app = APP_DESKTOP;
    private int selected = 0;
    private int boot = BOOT_TICKS;
    private final java.util.Map<BlockPos, Integer> lastEta = new java.util.HashMap<>();
    private final java.util.Map<BlockPos, Integer> impactShown = new java.util.HashMap<>();
    private int ticks = 0;
    private int confirm = 0;
    private int manualPage = 0;
    private int delayIdx = 0;
    private int salvoConfirm = 0;
    private int reconSel = -1;
    private ReconPayload recon;
    private int[] reconBefore;
    private int[] reconAfter;
    private boolean showHistory = false;
    private String toast = "";
    private int toastTicks = 0;
    private TextFieldWidget fieldX;
    private TextFieldWidget fieldY;
    private TextFieldWidget fieldZ;
    private String lastDraft = null;
    private BlockPos draftPad = null;
    private int lastMouseX;
    private int lastMouseY;

    // Map state
    private int mapCenterX;
    private int mapCenterZ;
    private int zoom = 2;
    private boolean routeMode = false;
    private List<BlockPos> editRoute = new ArrayList<>();

    // Layout: laptop lid (l*), display (s*), app window (w*).
    private int lx, ly, lw, lh, sx, sy, sw, sh, wx, wy, ww, wh;
    private int bezel = 9;

    public LaptopScreen(LaptopDataPayload data) {
        super(Text.literal("Laptop"));
        this.laptopPos = data.laptop();
        this.mapCenterX = laptopPos.getX();
        this.mapCenterZ = laptopPos.getZ();
        apply(data);
    }

    public BlockPos getLaptopPos() {
        return laptopPos;
    }

    private void apply(LaptopDataPayload data) {
        pads = new ArrayList<>(data.pads());
        radars = new ArrayList<>(data.radars());
        blips = new ArrayList<>(data.blips());
        history = new ArrayList<>(data.history());
        drafts.clear();
        for (int i = 0; i < Math.min(data.draftPads().size(), data.draftTexts().size()); i++) {
            drafts.put(data.draftPads().get(i), data.draftTexts().get(i));
        }
        if (draftPad != null && lastDraft != null) drafts.put(draftPad, lastDraft);
        selected = MathHelper.clamp(selected, 0, Math.max(0, pads.size() - 1));
        if (!pads.isEmpty()) editRoute = new ArrayList<>(pads.get(selected).route());
    }

    public void update(LaptopDataPayload data) {
        int oldPads = pads.size();
        int oldRadars = radars.size();
        int oldHistory = history.size();
        apply(data);
        if (!data.message().isEmpty()) showToast(data.message());
        if (pads.size() != oldPads || radars.size() != oldRadars || (showHistory && history.size() != oldHistory)) rebuild(false);
    }

    public void onRecon(ReconPayload p) {
        if (reconSel < 0 || reconSel >= pads.size() || !pads.get(reconSel).pos().equals(p.pad())) return;
        recon = p;
        reconBefore = unpack(p.before());
        reconAfter = unpack(p.after());
        if (!p.available()) showToast("No strike images for this pad yet");
    }

    private static int[] unpack(byte[] rgb) {
        int[] out = new int[rgb.length / 3];
        for (int i = 0; i < out.length; i++) {
            out[i] = 0xFF000000 | ((rgb[i * 3] & 0xFF) << 16) | ((rgb[i * 3 + 1] & 0xFF) << 8) | (rgb[i * 3 + 2] & 0xFF);
        }
        return out;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        // Intentionally empty: no blur, no dark overlay. The world stays visible behind the laptop.
    }

    @Override
    protected void init() {
        // Use as much of the screen as possible (the keyboard deck needs ~24 px below the lid),
        // so every app fits even with a big GUI scale.
        int availH = this.height - 28;
        lw = Math.min(this.width - 12, 520);
        lh = (int) (lw * 0.62);
        if (lh > availH) {
            lh = availH;
            lw = Math.min(this.width - 12, (int) (lh / 0.56));
        }
        boolean small = lh < 230;
        bezel = small ? 5 : 9;
        int margin = small ? 3 : 6;
        lx = (this.width - lw) / 2;
        ly = Math.max(2, (this.height - lh - 24) / 2);
        sx = lx + bezel;
        sy = ly + bezel;
        sw = lw - bezel * 2;
        sh = lh - bezel * 2;
        wx = sx + margin;
        wy = sy + margin;
        ww = sw - margin * 2;
        wh = sh - TASKBAR - margin * 2;
        rebuild(true);
    }

    // ------------------------------------------------------------------ layout helpers

    private int cx() { return wx + 5; }
    private int cy() { return wy + 17; }
    private int cw() { return ww - 10; }
    private int bottom() { return wy + wh - 4; }
    private int listW() { return Math.min(120, cw() * 34 / 100); }
    private int panelX() { return cx() + listW() + 8; }
    private int panelW() { return cw() - listW() - 8; }
    private int fieldW() { return Math.max(28, Math.min(60, (panelW() - 34) / 3)); }
    private int fieldX(int i) { return panelX() + 9 + i * (fieldW() + 12); }
    private int contentH() { return bottom() - cy(); }
    private boolean compact() { return contentH() < 160; }
    private int fieldTop() { return compact() ? cy() + 47 : cy() + 97; }
    private int padRowH() { return MathHelper.clamp((contentH() - 12) / Math.max(1, pads.size()), 10, 16); }
    private int mapX() { return cx(); }
    private int mapY() { return cy() - 2; }
    private int mapW() { return Math.max(60, cw() - 96); }
    private int mapH() { return Math.max(40, bottom() - mapY()); }
    private int colX() { return mapX() + mapW() + 6; }
    private int colW() { return cw() - mapW() - 6; }

    private int iconRows() {
        return Math.max(2, (sh - TASKBAR - 6) / 40);
    }

    private int[] iconRect(int i) {
        int rows = iconRows();
        return new int[]{sx + 8 + (i / rows) * 62, sy + 6 + (i % rows) * 40, 56, 36};
    }

    private PadInfo pad() {
        return pads.isEmpty() ? null : pads.get(MathHelper.clamp(selected, 0, pads.size() - 1));
    }

    // ------------------------------------------------------------------ widgets

    private void rebuild(boolean resetFields) {
        String oldX = fieldX != null ? fieldX.getText() : null;
        String oldY = fieldY != null ? fieldY.getText() : null;
        String oldZ = fieldZ != null ? fieldZ.getText() : null;
        this.clearChildren();
        hits.clear();
        fieldX = null;
        fieldY = null;
        fieldZ = null;

        addHit(sx, sy + sh - TASKBAR, 52, TASKBAR, "home");
        if (app == APP_DESKTOP) {
            for (int i = 0; i < ICON_APPS.length; i++) {
                int[] r = iconRect(i);
                addHit(r[0], r[1], r[2], r[3], ICON_APPS[i] == 0 ? "power" : "open:" + ICON_APPS[i]);
            }
        } else {
            addHit(wx + ww - 14, wy + 1, 13, 11, "close");
            switch (app) {
                case APP_MISSILES -> buildMissiles(resetFields, oldX, oldY, oldZ);
                case APP_MAP -> buildMap();
                case APP_RADAR -> buildRadar();
                case APP_CAMERA -> {
                    for (int i = 0; i < pads.size(); i++) addHit(cx() + cw() - 56, cy() + 14 + i * 16, 54, 13, "watch:" + i);
                }
                case APP_RECON -> {
                    for (int i = 0; i < pads.size(); i++) addHit(cx(), cy() + 12 + i * padRowH(), listW(), padRowH() - 1, "rsel:" + i);
                }
                case APP_NETWORK -> {
                    for (int i = 0; i < pads.size(); i++) addHit(cx() + cw() - 52, cy() + 12 + i * 14, 50, 12, "unlink:" + i);
                    int ry = cy() + 24 + pads.size() * 14;
                    for (int i = 0; i < radars.size(); i++) addHit(cx() + cw() - 52, ry + i * 14, 50, 12, "unlinkr:" + i);
                }
                case APP_MANUAL -> {
                    addHit(cx(), bottom() - 13, 44, 13, "prev");
                    addHit(cx() + cw() - 44, bottom() - 13, 44, 13, "next");
                }
                default -> {
                }
            }
        }
        for (Hit h : hits) {
            String id = h.id();
            this.addSelectableChild(ButtonWidget.builder(Text.empty(), b -> onHit(id))
                    .dimensions(h.x(), h.y(), h.w(), h.h()).build());
        }
    }

    private void buildMissiles(boolean resetFields, String oldX, String oldY, String oldZ) {
        int rowH = padRowH();
        for (int i = 0; i < pads.size(); i++) {
            int y = cy() + 12 + i * rowH;
            if (y + rowH - 1 > bottom()) break;
            addHit(cx(), y, listW(), rowH - 1, "sel:" + i);
        }
        PadInfo pad = pad();
        if (pad == null) return;
        String[] values = {"", "", ""};
        if (!resetFields && oldX != null) {
            values = new String[]{oldX, oldY, oldZ};
        } else if (drafts.containsKey(pad.pos())) {
            String[] parts = drafts.get(pad.pos()).split(";", -1);
            for (int i = 0; i < Math.min(3, parts.length); i++) values[i] = parts[i];
        } else if (pad.hasTarget()) {
            values = new String[]{String.valueOf(pad.target().getX()), String.valueOf(pad.target().getY()), String.valueOf(pad.target().getZ())};
        }
        fieldX = field(fieldX(0), values[0]);
        fieldY = field(fieldX(1), values[1]);
        fieldZ = field(fieldX(2), values[2]);
        draftPad = pad.pos();
        lastDraft = draftText();
        int px = panelX();
        int pw = panelW();
        if (compact()) addHit(px + pw - 46, cy() + 11, 46, 10, "hist");
        else addHit(px + pw - 50, fieldTop() - 13, 50, 11, "hist");
        if (showHistory) {
            int rows = historyRows();
            for (int i = 0; i < rows; i++) addHit(px, fieldTop() + 18 + i * 12, pw, 11, "hentry:" + i);
            addHit(px, fieldTop() + 20 + rows * 12, 80, 12, "hclear");
            return;
        }
        if (compact()) {
            int y = fieldTop() + 18;
            int h = 15;
            int w1 = pw * 24 / 100;
            int w2 = pw * 20 / 100;
            int w3 = pw * 32 / 100;
            int w4 = pw - w1 - w2 - w3 - 6;
            addHit(px, y, w1, h, "lock");
            addHit(px + w1 + 2, y, w2, h, "delay");
            addHit(px + w1 + w2 + 4, y, w3, h, "launch");
            addHit(px + w1 + w2 + w3 + 6, y, w4, h, "salvo");
        } else {
            addHit(px, fieldTop() + 19, 80, 14, "lock");
            addHit(px + 84, fieldTop() + 19, 80, 14, "delay");
            addHit(px, fieldTop() + 37, pw - 70, 18, "launch");
            addHit(px + pw - 66, fieldTop() + 37, 66, 18, "salvo");
        }
    }

    private int historyRows() {
        int fit = (bottom() - (fieldTop() + 18) - 16) / 12;
        return Math.max(0, Math.min(Math.min(6, fit), history.size()));
    }

    private int mapStep() {
        return mapH() >= 150 ? 17 : 13;
    }

    private void buildMap() {
        addHit(mapX(), mapY(), mapW(), mapH(), "map");
        int x = colX();
        int w = colW();
        int y = mapY();
        int st = mapStep();
        int h = st - 3;
        addHit(x, y, 14, h, "padprev");
        addHit(x + w - 14, y, 14, h, "padnext");
        addHit(x, y + st, w, h, "mode");
        addHit(x, y + st * 2, w, h, "undo");
        addHit(x, y + st * 3, w, h, "clear");
        addHit(x, y + st * 4, w / 2 - 1, h, "zin");
        addHit(x + w / 2 + 1, y + st * 4, w - w / 2 - 1, h, "zout");
        int q = (w - 6) / 4;
        addHit(x, y + st * 5, q, h, "pl");
        addHit(x + (q + 2), y + st * 5, q, h, "pu");
        addHit(x + 2 * (q + 2), y + st * 5, q, h, "pd");
        addHit(x + 3 * (q + 2), y + st * 5, q, h, "pr");
        addHit(x, y + st * 6, w, h, "center");
    }

    private void buildRadar() {
        int half = (radarListW() - 4) / 2;
        addHit(cx(), cy(), half, 14, "raoff");
        addHit(cx() + half + 4, cy(), half, 14, "raon");
        for (int i = 0; i < radars.size(); i++) addHit(cx() + radarListW() - 34, cy() + 20 + i * 16, 34, 13, "rtog:" + i);
    }

    private int radarListW() {
        return cw() * 56 / 100;
    }

    private void addHit(int x, int y, int w, int h, String id) {
        hits.add(new Hit(x, y, w, h, id));
    }

    private Hit find(String id) {
        for (Hit h : hits) if (h.id().equals(id)) return h;
        return null;
    }

    private TextFieldWidget field(int x, String value) {
        TextFieldWidget f = new TextFieldWidget(this.textRenderer, x, fieldTop(), fieldW(), 14, Text.literal("coordinate"));
        f.setMaxLength(9);
        f.setTextPredicate(s -> s.matches("-?\\d{0,8}"));
        f.setText(value);
        this.addSelectableChild(f);
        return f;
    }

    private String draftText() {
        if (fieldX == null) return null;
        return fieldX.getText() + ";" + fieldY.getText() + ";" + fieldZ.getText();
    }

    private void flushDraft() {
        String now = draftText();
        if (now == null || draftPad == null || now.equals(lastDraft)) return;
        lastDraft = now;
        drafts.put(draftPad, now);
        ClientPlayNetworking.send(new LaptopActionPayload(laptopPos, LaptopActionPayload.SAVE_DRAFT, draftPad, 0, 0, 0, now, List.of()));
    }

    private void switchApp(int newApp) {
        flushDraft();
        app = newApp;
        confirm = 0;
        manualPage = 0;
        showHistory = false;
        rebuild(true);
        send(LaptopActionPayload.REFRESH, BlockPos.ORIGIN);
    }

    private void selectPad(int i) {
        flushDraft();
        selected = MathHelper.clamp(i, 0, Math.max(0, pads.size() - 1));
        confirm = 0;
        showHistory = false;
        PadInfo p = pad();
        editRoute = p == null ? new ArrayList<>() : new ArrayList<>(p.route());
        rebuild(true);
    }

    private void onHit(String id) {
        if (boot > 0) return;
        if (id.equals("home") || id.equals("close")) {
            reconSel = -1;
            switchApp(APP_DESKTOP);
            return;
        }
        if (id.equals("power")) {
            this.close();
            return;
        }
        if (id.startsWith("open:")) {
            switchApp(Integer.parseInt(id.substring(5)));
            return;
        }
        if (id.startsWith("sel:")) {
            selectPad(Integer.parseInt(id.substring(4)));
            return;
        }
        if (id.startsWith("unlink:")) {
            int i = Integer.parseInt(id.substring(7));
            if (i < pads.size()) send(LaptopActionPayload.UNLINK, pads.get(i).pos());
            return;
        }
        if (id.startsWith("unlinkr:")) {
            int i = Integer.parseInt(id.substring(8));
            if (i < radars.size()) send(LaptopActionPayload.UNLINK_RADAR, radars.get(i).pos());
            return;
        }
        if (id.startsWith("rtog:")) {
            int i = Integer.parseInt(id.substring(5));
            if (i < radars.size()) send(LaptopActionPayload.RADAR_TOGGLE, radars.get(i).pos());
            return;
        }
        if (id.equals("raoff")) {
            send(LaptopActionPayload.RADARS_ALL_OFF, BlockPos.ORIGIN);
            return;
        }
        if (id.equals("raon")) {
            send(LaptopActionPayload.RADARS_ALL_ON, BlockPos.ORIGIN);
            return;
        }
        if (id.equals("prev")) {
            manualPage = Math.max(0, manualPage - 1);
            return;
        }
        if (id.equals("next")) {
            manualPage = Math.min(MANUAL.length - 1, manualPage + 1);
            return;
        }
        if (id.startsWith("rsel:")) {
            int i = Integer.parseInt(id.substring(5));
            if (i < pads.size()) {
                reconSel = i;
                recon = null;
                send(LaptopActionPayload.RECON, pads.get(i).pos());
            }
            return;
        }
        if (id.equals("salvo")) {
            if (salvoConfirm > 0) {
                send(LaptopActionPayload.SALVO, BlockPos.ORIGIN, DELAYS[delayIdx], 0, 0);
                salvoConfirm = 0;
            } else {
                salvoConfirm = 80;
                showToast("SALVO: every ready pad fires. Press again to confirm");
            }
            return;
        }
        if (id.equals("delay")) {
            delayIdx = (delayIdx + 1) % DELAYS.length;
            return;
        }
        if (id.startsWith("watch:")) {
            int i = Integer.parseInt(id.substring(6));
            if (i >= pads.size()) return;
            PadInfo p = pads.get(i);
            if (p.missileId() < 0) {
                showToast("No missile in flight from this pad");
            } else if (CameraController.start(p.missileId(), "PAD " + (i + 1))) {
                this.close();
            } else {
                showToast("NO SIGNAL - missile out of range");
            }
            return;
        }
        if (app == APP_MAP) {
            mapHit(id);
            return;
        }
        PadInfo pad = pad();
        if (pad == null) return;
        if (id.equals("hist")) {
            showHistory = !showHistory;
            rebuild(false);
            return;
        }
        if (id.equals("hclear")) {
            send(LaptopActionPayload.CLEAR_HISTORY, BlockPos.ORIGIN);
            showHistory = false;
            rebuild(false);
            return;
        }
        if (id.startsWith("hentry:")) {
            int i = Integer.parseInt(id.substring(7));
            if (i < history.size() && fieldX != null) {
                BlockPos h = history.get(i);
                fieldX.setText(String.valueOf(h.getX()));
                fieldY.setText(String.valueOf(h.getY()));
                fieldZ.setText(String.valueOf(h.getZ()));
                showHistory = false;
                rebuild(false);
                flushDraft();
            }
            return;
        }
        if (id.equals("lock")) {
            int[] c = readCoords();
            if (c != null) send(LaptopActionPayload.SET_TARGET, pad.pos(), c[0], c[1], c[2]);
            return;
        }
        if (id.equals("launch")) {
            if (pad.eta() >= 0 && (pad.flight() & MissileEntity.FLAG_LOITER) != 0) {
                // cruise missile circling over the target: this is the attack order
                send(LaptopActionPayload.STRIKE, pad.pos());
                return;
            }
            if (pad.status() == PadInfo.COUNTDOWN || pad.status() == PadInfo.SCHEDULED) {
                send(LaptopActionPayload.ABORT, pad.pos());
                confirm = 0;
                return;
            }
            if (pad.status() == PadInfo.NO_FUEL || pad.status() == PadInfo.FUELING) {
                showToast(pad.status() == PadInfo.FUELING ? "Fueling in progress (" + pad.fuelPercent() + "%)"
                        : "No fuel: put a filled Fuel Tank next to the pad");
                return;
            }
            if (pad.tier() < 0) {
                showToast("No missile on this launch pad");
                return;
            }
            if (pad.status() == PadInfo.LAUNCHED || pad.status() == PadInfo.OFFLINE) {
                showToast("Launch pad not ready");
                return;
            }
            int[] c = readCoords();
            if (c == null) return;
            if (confirm > 0) {
                ClientPlayNetworking.send(new LaptopActionPayload(laptopPos, LaptopActionPayload.LAUNCH, pad.pos(), c[0], c[1], c[2],
                        String.valueOf(DELAYS[delayIdx]), List.of()));
                confirm = 0;
            } else {
                confirm = 80;
                showToast("Press LAUNCH again to confirm");
            }
        }
    }

    private void mapHit(String id) {
        int bpc = ZOOMS[zoom];
        int viewBlocks = mapW() / CELL * bpc;
        PadInfo pad = pad();
        switch (id) {
            case "padprev" -> selectPad(selected - 1 < 0 ? pads.size() - 1 : selected - 1);
            case "padnext" -> selectPad(selected + 1 >= pads.size() ? 0 : selected + 1);
            case "mode" -> routeMode = !routeMode;
            case "zin" -> zoom = Math.max(0, zoom - 1);
            case "zout" -> zoom = Math.min(ZOOMS.length - 1, zoom + 1);
            case "pl" -> mapCenterX -= viewBlocks / 4;
            case "pr" -> mapCenterX += viewBlocks / 4;
            case "pu" -> mapCenterZ -= viewBlocks / 4;
            case "pd" -> mapCenterZ += viewBlocks / 4;
            case "center" -> {
                BlockPos c = pad == null ? laptopPos : pad.pos();
                mapCenterX = c.getX();
                mapCenterZ = c.getZ();
            }
            case "undo" -> {
                if (pad != null && !editRoute.isEmpty()) {
                    editRoute.remove(editRoute.size() - 1);
                    sendRoute(pad);
                }
            }
            case "clear" -> {
                if (pad != null) {
                    editRoute.clear();
                    sendRoute(pad);
                }
            }
            case "map" -> {
                if (pad == null) {
                    showToast("Link a launch pad first");
                    return;
                }
                int wxp = screenToWorldX(lastMouseX);
                int wzp = screenToWorldZ(lastMouseY);
                if (routeMode) {
                    if (editRoute.size() >= 8) {
                        showToast("Max 8 waypoints");
                        return;
                    }
                    editRoute.add(new BlockPos(wxp, 0, wzp));
                    sendRoute(pad);
                } else {
                    int h = MapCache.height(wxp, wzp);
                    int y = h == Integer.MIN_VALUE ? (pad.hasTarget() ? pad.target().getY() : pad.pos().getY()) : h;
                    send(LaptopActionPayload.SET_TARGET, pad.pos(), wxp, y, wzp);
                    String text = wxp + ";" + y + ";" + wzp;
                    drafts.put(pad.pos(), text);
                    ClientPlayNetworking.send(new LaptopActionPayload(laptopPos, LaptopActionPayload.SAVE_DRAFT, pad.pos(), 0, 0, 0, text, List.of()));
                }
            }
            default -> {
            }
        }
    }

    private void sendRoute(PadInfo pad) {
        ClientPlayNetworking.send(new LaptopActionPayload(laptopPos, LaptopActionPayload.SET_ROUTE, pad.pos(), 0, 0, 0, "",
                new ArrayList<>(editRoute)));
    }

    private int[] readCoords() {
        try {
            int x = Integer.parseInt(fieldX.getText().trim());
            int y = Integer.parseInt(fieldY.getText().trim());
            int z = Integer.parseInt(fieldZ.getText().trim());
            return new int[]{x, y, z};
        } catch (Exception e) {
            showToast("Enter the target X, Y and Z first");
            return null;
        }
    }

    private void send(int action, BlockPos pos) {
        send(action, pos, 0, 0, 0);
    }

    private void send(int action, BlockPos pos, int x, int y, int z) {
        ClientPlayNetworking.send(new LaptopActionPayload(laptopPos, action, pos, x, y, z, "", List.of()));
    }

    private void showToast(String text) {
        toast = text;
        toastTicks = 70;
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
        if (boot > 0) boot--;
        if (confirm > 0) confirm--;
        if (salvoConfirm > 0) salvoConfirm--;
        if (toastTicks > 0) toastTicks--;
        if (ticks % 10 == 0) flushDraft();
        int refresh = (app == 0 || app == APP_MAP || app == APP_RADAR || app == APP_CAMERA || app == APP_MISSILES) ? 10 : 20;
        if (boot == 0 && ticks % refresh == 0) send(LaptopActionPayload.REFRESH, BlockPos.ORIGIN);
        if (this.client != null && this.client.player != null
                && this.client.player.squaredDistanceTo(Vec3d.ofCenter(laptopPos)) > 100) {
            this.close();
        }
    }

    @Override
    public void removed() {
        flushDraft();
        super.removed();
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        drawLaptopBody(c);
        if (boot > 0) {
            drawBoot(c);
            return;
        }
        drawWallpaper(c);
        if (app == APP_DESKTOP) drawDesktop(c, mouseX, mouseY);
        else drawWindow(c, mouseX, mouseY, delta);
        drawTaskbar(c, mouseX, mouseY);
        if (toastTicks > 0 && !toast.isEmpty()) drawToast(c);
    }

    private void drawLaptopBody(DrawContext c) {
        rect(c, lx + 5, ly + 7, lw, lh + 24, 0x50000000);
        rect(c, lx + 2, ly, lw - 4, lh, 0xFF202227);
        rect(c, lx, ly + 2, lw, lh - 4, 0xFF202227);
        rect(c, lx + 2, ly, lw - 4, 1, 0xFF41454E);
        rect(c, lx + lw / 2 - 1, ly + 3, 3, 3, 0xFF0B0C0E);
        rect(c, lx + lw / 2, ly + 4, 1, 1, 0xFF2E7D4F);
        rect(c, sx - 1, sy - 1, sw + 2, sh + 2, 0xFF08090B);
        int hy = ly + lh;
        rect(c, lx + 10, hy, lw - 20, 3, 0xFF15161A);
        int deck = 20;
        for (int i = 0; i < deck; i++) {
            int col = lerpColor(0xFFB9BFC7, 0xFF8C929A, i / (float) deck);
            rect(c, lx - i / 2, hy + 3 + i, lw + i, 1, col);
        }
        int kx0 = lx + 18;
        int kw = lw - 36;
        for (int row = 0; row < 3; row++) {
            int y = hy + 6 + row * 4;
            for (int k = 0; k < 26; k++) {
                int x = kx0 + k * kw / 26;
                rect(c, x, y, Math.max(1, kw / 26 - 2), 2, 0xFF3A3E45);
            }
        }
        rect(c, lx + lw / 2 - 30, hy + 19, 60, 3, 0xFF9DA3AB);
    }

    private void drawBoot(DrawContext c) {
        rect(c, sx, sy, sw, sh, 0xFF000000);
        int mx = sx + sw / 2;
        int my = sy + sh / 2;
        glyph(c, 1, mx - 12, my - 30);
        centered(c, "BALLISTIC OS", mx, my + 2, 0xFFE8F1FF);
        float p = 1.0f - boot / (float) BOOT_TICKS;
        rect(c, mx - 50, my + 18, 100, 4, 0xFF1A1E24);
        rect(c, mx - 50, my + 18, (int) (100 * p), 4, 0xFF39C0FF);
        centered(c, "v" + MOD_VERSION, mx, my + 28, 0xFF5D6B7A);
    }

    private void drawWallpaper(DrawContext c) {
        c.fillGradient(sx, sy, sx + sw, sy + sh, 0xFF0B2340, 0xFF0F4C5C);
        for (int x = sx; x < sx + sw; x += 16) rect(c, x, sy, 1, sh, 0x10FFFFFF);
        for (int y = sy; y < sy + sh; y += 16) rect(c, sx, y, sw, 1, 0x10FFFFFF);
        String mark = "BALLISTIC OS";
        text(c, mark, sx + sw - textRenderer.getWidth(mark) - 8, sy + sh - TASKBAR - 12, 0x40FFFFFF);
    }

    private void drawDesktop(DrawContext c, int mx, int my) {
        int iconsRight = sx;
        for (int i = 0; i < ICON_APPS.length; i++) {
            int[] r = iconRect(i);
            iconsRight = Math.max(iconsRight, r[0] + r[2]);
            Hit h = find(ICON_APPS[i] == 0 ? "power" : "open:" + ICON_APPS[i]);
            if (h != null && h.contains(mx, my)) rect(c, r[0], r[1], r[2], r[3], 0x33FFFFFF);
            glyph(c, ICON_APPS[i] == 0 ? 0 : ICON_APPS[i], r[0] + r[2] / 2 - 12, r[1] + 3);
            centered(c, ICON_LABELS[i], r[0] + r[2] / 2, r[1] + r[3] - 10, 0xFFFFFFFF);
        }
        int px = sx + sw - 150;
        int py = sy + 8;
        if (px < iconsRight + 6) return;
        rect(c, px, py, 140, 88, 0xB0101820);
        border(c, px, py, 140, 88, 0xFF2C3A4A);
        text(c, "SYSTEM STATUS", px + 6, py + 5, 0xFF7FA7C9);
        int armed = 0;
        int counting = 0;
        int flying = 0;
        for (PadInfo p : pads) {
            if (p.tier() >= 0) armed++;
            if (p.status() == PadInfo.COUNTDOWN || p.status() == PadInfo.SCHEDULED) counting++;
            if (p.eta() >= 0) flying++;
        }
        int online = 0;
        int jammed = 0;
        for (RadarInfo r : radars) {
            if (r.exists() && r.enabled()) online++;
            if (r.jammed()) jammed++;
        }
        text(c, "Linked pads:   " + pads.size(), px + 6, py + 18, 0xFFE8EEF5);
        text(c, "Armed:         " + armed, px + 6, py + 29, armed > 0 ? 0xFFF2C14E : 0xFFE8EEF5);
        text(c, "Countdowns:    " + counting, px + 6, py + 40, counting > 0 ? 0xFFFF7A3D : 0xFFE8EEF5);
        text(c, "In flight:     " + flying, px + 6, py + 51, flying > 0 ? 0xFF39C0FF : 0xFFE8EEF5);
        text(c, "Radars online: " + online + "/" + radars.size(), px + 6, py + 62, jammed > 0 ? 0xFFF2C14E : 0xFFE8EEF5);
        boolean threat = false;
        for (com.ballisticops.network.RadarBlip b : blips) if (b.kind() == com.ballisticops.network.RadarBlip.THREAT) threat = true;
        String st = jammed > 0 ? "RADAR JAMMED" : threat ? "THREAT DETECTED" : "Airspace clear";
        text(c, st, px + 6, py + 75, jammed > 0 ? 0xFFF2C14E : threat ? ((ticks / 6) % 2 == 0 ? 0xFFFF4040 : 0xFFB02020) : 0xFF4CD97B);
        miniRadar(c, px, py + 94);
    }

    /** 0.6: live mini radar on the desktop: every contact of the linked radars as a dot around this laptop. */
    private void miniRadar(DrawContext c, int px, int py) {
        int h = 104;
        if (radars.isEmpty() || py + h > sy + sh - 4) return;
        rect(c, px, py, 140, h, 0xB0101820);
        border(c, px, py, 140, h, 0xFF2C3A4A);
        text(c, "AIRSPACE", px + 6, py + 4, 0xFF7FA7C9);
        int maxRange = 64;
        for (RadarInfo r : radars) if (r.exists() && r.enabled()) maxRange = Math.max(maxRange, r.range());
        text(c, maxRange + "m", px + 134 - textRenderer.getWidth(maxRange + "m"), py + 4, 0xFF6F8296);
        int rad = 42;
        int ox = px + 70;
        int oy = py + 14 + rad + 2;
        circleRaw(c, ox, oy, rad, 0x802E8A50);
        circleRaw(c, ox, oy, rad / 2, 0x502E8A50);
        c.fill(ox - rad, oy, ox + rad, oy + 1, 0x302E8A50);
        c.fill(ox, oy - rad, ox + 1, oy + rad, 0x302E8A50);
        double a = ticks * 0.12;
        for (int k = 0; k < 6; k++) {
            double aa = a - k * 0.07;
            int alpha = 180 - k * 28;
            for (int i = 3; i < rad; i += 2) c.fill(ox + (int) (Math.cos(aa) * i), oy + (int) (Math.sin(aa) * i),
                    ox + (int) (Math.cos(aa) * i) + 1, oy + (int) (Math.sin(aa) * i) + 1, (alpha << 24) | 0x4CD97B);
        }
        double scale = rad / (double) maxRange;
        for (com.ballisticops.network.RadarBlip b : blips) {
            int x = ox + (int) ((b.x() - laptopPos.getX()) * scale);
            int y = oy + (int) ((b.z() - laptopPos.getZ()) * scale);
            if ((x - ox) * (x - ox) + (y - oy) * (y - oy) > rad * rad) continue;
            heading(c, x, y, b, 6, b.color(true) & 0x90FFFFFF);
            c.fill(x - 1, y - 1, x + 2, y + 2, b.color((ticks / 5) % 2 == 0));
        }
        c.fill(ox, oy, ox + 1, oy + 1, 0xFFFFFFFF);
    }

    /** A short line from a contact toward where it is flying. */
    private static void heading(DrawContext c, int x, int y, com.ballisticops.network.RadarBlip b, int len, int col) {
        double v = Math.sqrt(b.vx() * b.vx() + b.vz() * b.vz());
        if (v < 0.05) return;
        double dx = b.vx() / v;
        double dz = b.vz() / v;
        for (int i = 2; i <= len; i++) {
            int px = x + (int) Math.round(dx * i);
            int py = y + (int) Math.round(dz * i);
            c.fill(px, py, px + 1, py + 1, col);
        }
    }

    private void glyph(DrawContext c, int kind, int x, int y) {
        switch (kind) {
            case 1 -> { // missile
                rect(c, x + 10, y, 4, 2, 0xFF2A2C2E);
                rect(c, x + 9, y + 2, 6, 14, 0xFFE9E9E4);
                rect(c, x + 9, y + 6, 6, 2, 0xFFB4261E);
                rect(c, x + 6, y + 12, 3, 5, 0xFF8A9096);
                rect(c, x + 15, y + 12, 3, 5, 0xFF8A9096);
                rect(c, x + 10, y + 16, 4, 3, 0xFFFF8A2A);
            }
            case 2 -> { // map
                rect(c, x + 2, y + 2, 20, 16, 0xFF3E7A3A);
                rect(c, x + 2, y + 10, 9, 8, 0xFF2D5FA8);
                rect(c, x + 14, y + 4, 6, 5, 0xFF8A7A5A);
                rect(c, x + 12, y + 8, 2, 2, 0xFFFF4040);
                for (int i = 0; i < 4; i++) rect(c, x + 4 + i * 4, y + 15 - i * 2, 2, 2, 0xFF39C0FF);
            }
            case 3 -> { // radar
                rect(c, x + 2, y + 2, 20, 18, 0xFF0E2A18);
                rect(c, x + 11, y + 2, 1, 18, 0xFF2E8A50);
                rect(c, x + 2, y + 11, 20, 1, 0xFF2E8A50);
                for (int i = 0; i < 8; i++) rect(c, x + 12 + i, y + 10 - i, 1, 1, 0xFF4CD97B);
                rect(c, x + 16, y + 6, 2, 2, 0xFFFF4040);
            }
            case 4 -> { // camera
                rect(c, x + 3, y + 6, 14, 10, 0xFF3A3E45);
                rect(c, x + 17, y + 8, 5, 6, 0xFF3A3E45);
                rect(c, x + 7, y + 8, 6, 6, 0xFF39D7FF);
                rect(c, x + 5, y + 4, 4, 2, 0xFF3A3E45);
                rect(c, x + 4, y + 7, 1, 1, 0xFFFF4040);
            }
            case 5 -> { // network
                rect(c, x + 11, y + 2, 2, 14, 0xFF7FD3FF);
                rect(c, x + 3, y + 8, 18, 2, 0xFF7FD3FF);
                rect(c, x + 9, y, 6, 5, 0xFF39C0FF);
                rect(c, x + 1, y + 6, 6, 6, 0xFF39C0FF);
                rect(c, x + 17, y + 6, 6, 6, 0xFF39C0FF);
                rect(c, x + 9, y + 13, 6, 6, 0xFF39C0FF);
            }
            case 6 -> { // manual
                rect(c, x + 4, y + 1, 16, 18, 0xFF8B5A2B);
                rect(c, x + 6, y + 2, 13, 16, 0xFFF1E9D2);
                for (int i = 0; i < 5; i++) rect(c, x + 8, y + 5 + i * 3, 9, 1, 0xFF8A8270);
            }
            case 7 -> { // satellite
                rect(c, x + 9, y + 7, 6, 6, 0xFFD0D4DA);
                rect(c, x + 1, y + 8, 7, 4, 0xFF2D5FA8);
                rect(c, x + 16, y + 8, 7, 4, 0xFF2D5FA8);
                rect(c, x + 11, y + 13, 2, 4, 0xFF8A9096);
                rect(c, x + 8, y + 17, 8, 2, 0xFF39C0FF);
                rect(c, x + 11, y + 4, 2, 3, 0xFFFF4040);
            }
            default -> { // power
                rect(c, x + 6, y + 4, 12, 12, 0xFFE04848);
                rect(c, x + 8, y + 6, 8, 8, 0xFF7A1F1F);
                rect(c, x + 11, y + 2, 2, 8, 0xFFFFFFFF);
            }
        }
    }

    private void drawWindow(DrawContext c, int mx, int my, float delta) {
        rect(c, wx + 3, wy + 3, ww, wh, 0x66000000);
        rect(c, wx, wy, ww, wh, 0xF2141A22);
        rect(c, wx, wy, ww, 13, 0xFF1F6FB2);
        text(c, APP_NAMES[app], wx + 5, wy + 3, 0xFFFFFFFF);
        Hit close = find("close");
        if (close != null) {
            rect(c, close.x(), close.y(), close.w(), close.h(), close.contains(mx, my) ? 0xFFE04848 : 0xFF2A80C4);
            centered(c, "x", close.x() + close.w() / 2, close.y() + 1, 0xFFFFFFFF);
        }
        border(c, wx, wy, ww, wh, 0xFF2C3A4A);
        switch (app) {
            case APP_MISSILES -> drawMissiles(c, mx, my, delta);
            case APP_MAP -> drawMap(c, mx, my);
            case APP_RADAR -> drawRadar(c, mx, my);
            case APP_CAMERA -> drawCamera(c, mx, my);
            case APP_NETWORK -> drawNetwork(c, mx, my);
            case APP_MANUAL -> drawManual(c, mx, my);
            case APP_RECON -> drawRecon(c, mx, my);
            default -> {
            }
        }
    }

    private void noPads(DrawContext c) {
        int mid = wx + ww / 2;
        centered(c, "NO LAUNCH PADS LINKED", mid, cy() + 30, 0xFFF2C14E);
        centered(c, "Right-click a Launch Pad with a Signal Linker,", mid, cy() + 48, 0xFFB8C4D0);
        centered(c, "then right-click this Laptop to connect them.", mid, cy() + 60, 0xFFB8C4D0);
    }

    private void drawMissiles(DrawContext c, int mx, int my, float delta) {
        int x0 = cx();
        int y0 = cy();
        if (pads.isEmpty()) {
            noPads(c);
            return;
        }
        boolean compact = compact();
        text(c, "LAUNCH PADS", x0, y0 + 1, 0xFF7FA7C9);
        int rowH = padRowH();
        for (int i = 0; i < pads.size(); i++) {
            PadInfo p = pads.get(i);
            Hit h = find("sel:" + i);
            if (h == null) continue;
            boolean sel = i == selected;
            rect(c, h.x(), h.y(), h.w(), h.h(), sel ? 0xFF22496E : h.contains(mx, my) ? 0xFF1C2E40 : 0xFF151F2A);
            int ty = h.y() + (h.h() - 8) / 2;
            rect(c, h.x() + 3, ty + 1, 5, 5, statusColor(p));
            text(c, "PAD " + (i + 1), h.x() + 12, ty, 0xFFE8EEF5);
            MissileTier t = MissileTier.byIndex(p.tier());
            if (t != null) text(c, t.shortName, h.x() + h.w() - textRenderer.getWidth(t.shortName) - 3, ty, 0xFF8FA3B8);
        }
        rect(c, x0 + listW() + 3, y0, 1, bottom() - y0, 0xFF2C3A4A);

        PadInfo pad = pad();
        int px = panelX();
        int pw = panelW();
        MissileTier t = MissileTier.byIndex(pad.tier());
        String loc = pad.pos().getX() + ", " + pad.pos().getY() + ", " + pad.pos().getZ();
        int rangeMax = t == null ? 0 : t.range;
        String rangeText = "";
        boolean outOfRange = false;
        if (pad.hasTarget()) {
            double d = plannedDistance(pad, pad.target());
            outOfRange = t != null && d > t.range;
            rangeText = "RNG " + (int) d + (t != null ? "/" + rangeMax : "") + " m";
        }
        String tgt = pad.hasTarget() ? pad.target().getX() + " / " + pad.target().getY() + " / " + pad.target().getZ() : "NOT SET";
        if (compact) {
            String head = "PAD " + (selected + 1) + "  " + (t == null ? "EMPTY" : t.displayName.toUpperCase());
            text(c, trim(head, pw - textRenderer.getWidth(loc) - 6), px, y0 + 1, 0xFFFFFFFF);
            text(c, loc, px + pw - textRenderer.getWidth(loc), y0 + 1, 0xFF6F8296);
            text(c, trim(statusText(pad), pw - 50), px, y0 + 12, statusColor(pad));
            text(c, "TGT " + tgt, px, y0 + 23, 0xFFE8EEF5);
            if (!rangeText.isEmpty()) text(c, rangeText, px + pw - textRenderer.getWidth(rangeText), y0 + 23, outOfRange ? 0xFFFF5050 : 0xFF8FA3B8);
            drawFuelOrFlight(c, pad, t, px, y0 + 34, pw);
            String rt = pad.route().isEmpty() ? "DIRECT" : pad.route().size() + " WP";
            text(c, rt, px + pw - textRenderer.getWidth(rt), y0 + 34, pad.route().isEmpty() ? 0xFF8FA3B8 : 0xFF39C0FF);
        } else {
            text(c, "LAUNCH PAD " + (selected + 1), px, y0 + 1, 0xFFFFFFFF);
            text(c, loc, px + pw - textRenderer.getWidth(loc), y0 + 1, 0xFF6F8296);
            rect(c, px, y0 + 12, pw, 20, 0xFF0E151D);
            if (t != null) {
                c.drawItem(new ItemStack(ModItems.missileFor(t)), px + 2, y0 + 14);
                text(c, trim(t.displayName.toUpperCase(), pw - 90), px + 22, y0 + 18, 0xFFE8EEF5);
                String mr = "MAX " + t.range + " m";
                text(c, mr, px + pw - textRenderer.getWidth(mr) - 4, y0 + 18, 0xFF8FA3B8);
            } else {
                text(c, "NO MISSILE (load one on the pad)", px + 4, y0 + 18, 0xFF8A97A6);
            }
            text(c, "STATUS", px, y0 + 37, 0xFF7FA7C9);
            text(c, trim(statusText(pad), pw - 46), px + 44, y0 + 37, statusColor(pad));
            text(c, "TARGET", px, y0 + 49, 0xFF7FA7C9);
            text(c, tgt, px + 44, y0 + 49, 0xFFE8EEF5);
            if (!rangeText.isEmpty()) text(c, rangeText, px + pw - textRenderer.getWidth(rangeText), y0 + 49, outOfRange ? 0xFFFF5050 : 0xFF8FA3B8);
            text(c, "ROUTE", px, y0 + 61, 0xFF7FA7C9);
            text(c, pad.route().isEmpty() ? "DIRECT" : pad.route().size() + " WAYPOINTS (Tactical Map)", px + 44, y0 + 61,
                    pad.route().isEmpty() ? 0xFF8FA3B8 : 0xFF39C0FF);
            text(c, pad.eta() >= 0 ? "FLIGHT" : "FUEL", px, y0 + 73, 0xFF7FA7C9);
            drawFuelOrFlight(c, pad, t, px + 44, y0 + 73, pw - 44);
            text(c, "TARGET COORDINATES", px, fieldTop() - 11, 0xFF7FA7C9);
        }
        button(c, find("hist"), showHistory ? "HIDE" : "HISTORY", 0xFF2A3A4A, mx, my, true);
        String[] labels = {"X", "Y", "Z"};
        TextFieldWidget[] fields = {fieldX, fieldY, fieldZ};
        for (int i = 0; i < 3; i++) {
            text(c, labels[i], fieldX(i) - 8, fieldTop() + 3, 0xFFB8C4D0);
            if (fields[i] != null) fields[i].render(c, mx, my, delta);
        }

        if (showHistory) {
            int rows = historyRows();
            int top = fieldTop() + 18;
            rect(c, px, top - 2, pw, rows * 12 + 18, 0xF0101820);
            if (history.isEmpty()) text(c, "No targets yet", px + 4, top + 2, 0xFF8A97A6);
            for (int i = 0; i < rows; i++) {
                Hit h = find("hentry:" + i);
                if (h == null) continue;
                BlockPos hp = history.get(i);
                if (h.contains(mx, my)) rect(c, h.x(), h.y(), h.w(), h.h(), 0xFF1C2E40);
                text(c, (i + 1) + ".  " + hp.getX() + " / " + hp.getY() + " / " + hp.getZ(), h.x() + 4, h.y() + 2, 0xFFE8EEF5);
            }
            button(c, find("hclear"), "CLEAR HISTORY", 0xFF7A2323, mx, my, !history.isEmpty());
            return;
        }
        button(c, find("lock"), compact ? "LOCK" : "LOCK TARGET", 0xFF2A5D8A, mx, my, true);
        int delay = DELAYS[delayIdx];
        button(c, find("delay"), delay == 0 ? (compact ? "T+0" : "DELAY: NONE") : (compact ? "T+" + delay : "DELAY: " + delay + " s"),
                delay == 0 ? 0xFF2A3A4A : 0xFF6A4A12, mx, my, true);
        Hit launch = find("launch");
        boolean blink = (ticks / 6) % 2 == 0;
        if (pad.eta() >= 0 && (pad.flight() & MissileEntity.FLAG_LOITER) != 0) {
            button(c, launch, "ATTACK", blink ? 0xFFE03030 : 0xFF8E1C1C, mx, my, true);
        } else if (pad.status() == PadInfo.COUNTDOWN || pad.status() == PadInfo.SCHEDULED) {
            int sec = pad.status() == PadInfo.COUNTDOWN ? (pad.countdown() + 19) / 20 : (pad.scheduled() + 100 + 19) / 20;
            button(c, launch, "ABORT T-" + sec, blink ? 0xFFD9641E : 0xFFB04E14, mx, my, true);
        } else if (pad.status() == PadInfo.READY || pad.status() == PadInfo.NO_TARGET) {
            if (confirm > 0) button(c, launch, compact ? "CONFIRM" : "CONFIRM LAUNCH", blink ? 0xFFE03030 : 0xFF8E1C1C, mx, my, true);
            else button(c, launch, "LAUNCH", 0xFFB42828, mx, my, true);
        } else {
            button(c, launch, pad.status() == PadInfo.FUELING ? "FUELING" : "LAUNCH", 0xFF2A2F36, mx, my, false);
        }
        int ready = 0;
        for (PadInfo p : pads) if (p.status() == PadInfo.READY) ready++;
        String salvo = salvoConfirm > 0 ? "CONFIRM" : "SALVO" + (ready > 0 && !compact ? " x" + ready : "");
        button(c, find("salvo"), salvo, salvoConfirm > 0 ? (blink ? 0xFFE03030 : 0xFF8E1C1C) : 0xFF7A2323, mx, my, ready > 0);
    }

    private void drawFuelOrFlight(DrawContext c, PadInfo pad, MissileTier t, int x, int y, int w) {
        if (pad.eta() >= 0) {
            boolean failed = (pad.flight() & MissileEntity.FLAG_FAILED) != 0;
            String s = failed ? "MALFUNCTION!  T-" + (pad.eta() + 19) / 20 + " s" : "IN FLIGHT - IMPACT IN " + (pad.eta() + 19) / 20 + " s";
            if (!failed && (pad.flight() & MissileEntity.FLAG_LOITER) != 0) s = "OVER TARGET - LOCK NEW TARGET OR PRESS ATTACK";
            else if (!failed && (pad.flight() & MissileEntity.FLAG_HOMING) != 0) s = "RADAR LOCK - " + s;
            double[] tel = failed ? null : ClientMissileFx.telemetry(pad.missileId());
            if (tel != null) s += String.format("  ALT %d m  M%.1f", (int) tel[0], tel[1]);
            text(c, trim(s, w - 30), x, y, failed ? ((ticks / 5) % 2 == 0 ? 0xFFFF4040 : 0xFFB02020) : 0xFF39C0FF);
            lastEta.put(pad.pos(), pad.eta());
            return;
        }
        Integer was = lastEta.remove(pad.pos());
        if (was != null) impactShown.put(pad.pos(), (ticks + 120) * (was < 60 ? 1 : -1));
        Integer until = impactShown.get(pad.pos());
        if (until != null && Math.abs(until) > ticks && t == null) {
            boolean hit = until > 0;
            text(c, hit ? "IMPACT CONFIRMED" : "SIGNAL LOST", x, y, hit ? 0xFF4CD97B : 0xFFF2C14E);
            return;
        }
        if (t == null) {
            text(c, "-", x, y, 0xFF8A97A6);
            return;
        }
        int bw = Math.min(60, Math.max(24, w / 3));
        rect(c, x, y + 1, bw, 6, 0xFF0E151D);
        int pct = MathHelper.clamp(pad.fuelPercent(), 0, 100);
        rect(c, x, y + 1, bw * pct / 100, 6, pct >= 100 ? 0xFF4CD97B : 0xFFF2C14E);
        border(c, x, y + 1, bw, 6, 0xFF2C3A4A);
        String label = pct >= 100 ? "FUELED" : pad.status() == PadInfo.FUELING ? pct + "%" : "NO FUEL";
        text(c, label, x + bw + 4, y, pct >= 100 ? 0xFF4CD97B : pad.status() == PadInfo.FUELING ? 0xFFF2C14E : 0xFFFF7A3D);
    }

    private String trim(String s, int maxW) {
        if (textRenderer.getWidth(s) <= maxW) return s;
        String out = s;
        while (out.length() > 1 && textRenderer.getWidth(out + "..") > maxW) out = out.substring(0, out.length() - 1);
        return out + "..";
    }

    private static double plannedDistance(PadInfo pad, BlockPos target) {
        double sum = 0;
        double px = pad.pos().getX() + 0.5;
        double pz = pad.pos().getZ() + 0.5;
        for (BlockPos wp : pad.route()) {
            sum += Math.hypot(wp.getX() + 0.5 - px, wp.getZ() + 0.5 - pz);
            px = wp.getX() + 0.5;
            pz = wp.getZ() + 0.5;
        }
        return sum + Math.hypot(target.getX() + 0.5 - px, target.getZ() + 0.5 - pz);
    }

    // ------------------------------------------------------------------ map

    private int worldToScreenX(double x) {
        return mapX() + mapW() / 2 + (int) Math.floor((x - mapCenterX) / ZOOMS[zoom] * CELL);
    }

    private int worldToScreenZ(double z) {
        return mapY() + mapH() / 2 + (int) Math.floor((z - mapCenterZ) / ZOOMS[zoom] * CELL);
    }

    private int screenToWorldX(int px) {
        return mapCenterX + (int) Math.floor((px - (mapX() + mapW() / 2)) / (double) CELL * ZOOMS[zoom]);
    }

    private int screenToWorldZ(int py) {
        return mapCenterZ + (int) Math.floor((py - (mapY() + mapH() / 2)) / (double) CELL * ZOOMS[zoom]);
    }

    private boolean inMap(int x, int y) {
        return x >= mapX() && y >= mapY() && x < mapX() + mapW() && y < mapY() + mapH();
    }

    private void drawMap(DrawContext c, int mx, int my) {
        int x0 = mapX();
        int y0 = mapY();
        int w = mapW();
        int h = mapH();
        int bpc = ZOOMS[zoom];
        int cols = w / CELL;
        int rows = h / CELL;
        rect(c, x0, y0, w, h, 0xFF0B0F14);
        for (int r = 0; r < rows; r++) {
            int py = y0 + r * CELL;
            int wz = screenToWorldZ(py + CELL / 2);
            int runStart = 0;
            int runColor = cellColor(screenToWorldX(x0 + CELL / 2), wz, 0, r);
            for (int col = 1; col <= cols; col++) {
                int color = col < cols ? cellColor(screenToWorldX(x0 + col * CELL + CELL / 2), wz, col, r) : 0x01000000;
                if (color != runColor) {
                    rect(c, x0 + runStart * CELL, py, (col - runStart) * CELL, CELL, runColor);
                    runStart = col;
                    runColor = color;
                }
            }
        }
        // Radar coverage rings
        for (RadarInfo r : radars) {
            if (!r.exists()) continue;
            int rx = worldToScreenX(r.pos().getX() + 0.5);
            int rz = worldToScreenZ(r.pos().getZ() + 0.5);
            int rad = (int) (r.range() / (double) bpc * CELL);
            int col = r.enabled() ? 0x904CD97B : 0x60808080;
            if (rad > 3 && rad < 3000) ring(c, rx, rz, rad, col);
            dot(c, rx, rz, 2, r.enabled() ? 0xFF4CD97B : 0xFF808080);
        }
        // Route & target of the selected pad
        PadInfo sel = pad();
        if (sel != null) {
            double lastX = sel.pos().getX() + 0.5;
            double lastZ = sel.pos().getZ() + 0.5;
            for (int i = 0; i < editRoute.size(); i++) {
                BlockPos wp = editRoute.get(i);
                dotted(c, worldToScreenX(lastX), worldToScreenZ(lastZ), worldToScreenX(wp.getX() + 0.5), worldToScreenZ(wp.getZ() + 0.5), 0xFF39C0FF);
                lastX = wp.getX() + 0.5;
                lastZ = wp.getZ() + 0.5;
            }
            if (sel.hasTarget()) {
                int tx = worldToScreenX(sel.target().getX() + 0.5);
                int tz = worldToScreenZ(sel.target().getZ() + 0.5);
                dotted(c, worldToScreenX(lastX), worldToScreenZ(lastZ), tx, tz, 0xFFFF7A3D);
                for (int k = -3; k <= 3; k++) {
                    dot(c, tx + k, tz + k, 0, 0xFFFF3030);
                    dot(c, tx + k, tz - k, 0, 0xFFFF3030);
                }
            }
            for (int i = 0; i < editRoute.size(); i++) {
                BlockPos wp = editRoute.get(i);
                int px = worldToScreenX(wp.getX() + 0.5);
                int pz = worldToScreenZ(wp.getZ() + 0.5);
                dot(c, px, pz, 2, 0xFF39C0FF);
                if (inMap(px + 3, pz - 9)) text(c, String.valueOf(i + 1), px + 3, pz - 9, 0xFFFFFFFF);
            }
        }
        // Pads, laptop, threats
        for (int i = 0; i < pads.size(); i++) {
            PadInfo p = pads.get(i);
            int px = worldToScreenX(p.pos().getX() + 0.5);
            int pz = worldToScreenZ(p.pos().getZ() + 0.5);
            dot(c, px, pz, i == selected ? 3 : 2, i == selected ? 0xFFF2C14E : 0xFFB89530);
            if (inMap(px + 4, pz + 2)) text(c, "P" + (i + 1), px + 4, pz + 2, 0xFFF2C14E);
        }
        dot(c, worldToScreenX(laptopPos.getX() + 0.5), worldToScreenZ(laptopPos.getZ() + 0.5), 2, 0xFFFFFFFF);
        for (com.ballisticops.network.RadarBlip b : blips) {
            int bx = worldToScreenX(b.x());
            int bz = worldToScreenZ(b.z());
            dot(c, bx, bz, 2, b.color((ticks / 5) % 2 == 0));
            heading(c, bx, bz, b, 8, b.color(true) & 0x90FFFFFF);
        }
        // Predicted impact points of our missiles in flight.
        for (PadInfo p : pads) {
            if (p.eta() < 0) continue;
            int ix = worldToScreenX(p.impact().getX() + 0.5);
            int iz = worldToScreenZ(p.impact().getZ() + 0.5);
            int pulse = 3 + (ticks % 12) / 2;
            ring(c, ix, iz, pulse, 0xFFFF3030);
            ring(c, ix, iz, 2, 0xFFFFD27F);
            String label = "T-" + (p.eta() + 19) / 20 + "s";
            if (inMap(ix + 6, iz - 4)) text(c, label, ix + 6, iz - 4, 0xFFFFD27F);
        }
        border(c, x0, y0, w, h, 0xFF2C3A4A);
        if (inMap(mx, my)) {
            rect(c, mx, y0, 1, h, 0x30FFFFFF);
            rect(c, x0, my, w, 1, 0x30FFFFFF);
        }

        // Control column
        int cx0 = colX();
        int cw0 = colW();
        int y = y0;
        int st = mapStep();
        String padLabel = sel == null ? "NO PAD" : "PAD " + (selected + 1);
        button(c, find("padprev"), "<", 0xFF2A3A4A, mx, my, pads.size() > 1);
        button(c, find("padnext"), ">", 0xFF2A3A4A, mx, my, pads.size() > 1);
        centered(c, padLabel, cx0 + cw0 / 2, y + (st - 3 - 8) / 2 + 1, 0xFFF2C14E);
        button(c, find("mode"), routeMode ? "MODE: ROUTE" : "MODE: TARGET", routeMode ? 0xFF1F6FB2 : 0xFFB04E14, mx, my, true);
        button(c, find("undo"), "UNDO POINT", 0xFF2A3A4A, mx, my, !editRoute.isEmpty());
        button(c, find("clear"), "CLEAR ROUTE", 0xFF7A2323, mx, my, !editRoute.isEmpty());
        button(c, find("zin"), "ZOOM +", 0xFF2A3A4A, mx, my, zoom > 0);
        button(c, find("zout"), "ZOOM -", 0xFF2A3A4A, mx, my, zoom < ZOOMS.length - 1);
        button(c, find("pl"), "<", 0xFF2A3A4A, mx, my, true);
        button(c, find("pu"), "^", 0xFF2A3A4A, mx, my, true);
        button(c, find("pd"), "v", 0xFF2A3A4A, mx, my, true);
        button(c, find("pr"), ">", 0xFF2A3A4A, mx, my, true);
        button(c, find("center"), "CENTER ON PAD", 0xFF2A3A4A, mx, my, true);
        int iy = y + st * 7 + 2;
        int lim = bottom() - 9;
        if (iy <= lim) text(c, "WAYPOINTS " + editRoute.size() + "/8", cx0, iy, 0xFF39C0FF);
        if (iy + 11 <= lim) text(c, "1 px = " + Math.max(1, bpc / CELL) + " m", cx0, iy + 11, 0xFF6F8296);
        if (inMap(mx, my)) {
            int wxp = screenToWorldX(mx);
            int wzp = screenToWorldZ(my);
            String pos = "X " + wxp + "  Z " + wzp;
            int hh = MapCache.height(wxp, wzp);
            if (hh != Integer.MIN_VALUE) pos += "  Y " + hh;
            // Cursor read-out drawn inside the map (bottom-left), so it is always visible.
            int tw = textRenderer.getWidth(pos) + 6;
            rect(c, x0 + 2, y0 + h - 13, tw, 11, 0xC0000000);
            text(c, pos, x0 + 5, y0 + h - 11, 0xFFE8EEF5);
            if (sel != null) {
                double d = plannedDistance(sel, new BlockPos(wxp, 0, wzp));
                MissileTier mt = MissileTier.byIndex(sel.tier());
                String rs = (int) d + " m";
                boolean bad = mt != null && d > mt.range;
                rect(c, x0 + 2, y0 + h - 25, textRenderer.getWidth(rs) + 6, 11, 0xC0000000);
                text(c, rs, x0 + 5, y0 + h - 23, bad ? 0xFFFF5050 : 0xFF8FA3B8);
            }
        }
    }

    private int cellColor(int wxp, int wzp, int col, int row) {
        int color = MapCache.color(wxp, wzp);
        if (color != 0) return color;
        return ((col / 4 + row / 4) % 2 == 0) ? 0xFF151A21 : 0xFF11151B;
    }

    private void dot(DrawContext c, int x, int y, int r, int color) {
        if (!inMap(x, y)) return;
        int x1 = Math.max(mapX(), x - r);
        int y1 = Math.max(mapY(), y - r);
        int x2 = Math.min(mapX() + mapW(), x + r + 1);
        int y2 = Math.min(mapY() + mapH(), y + r + 1);
        c.fill(x1, y1, x2, y2, color);
    }

    private void dotted(DrawContext c, int x1, int y1, int x2, int y2, int color) {
        double len = Math.hypot(x2 - x1, y2 - y1);
        int steps = (int) Math.min(800, len / 3);
        for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0 : i / (double) steps;
            int x = (int) Math.round(x1 + (x2 - x1) * t);
            int y = (int) Math.round(y1 + (y2 - y1) * t);
            dot(c, x, y, 0, color);
        }
    }

    private void ring(DrawContext c, int ox, int oy, int r, int color) {
        int steps = Math.min(720, Math.max(32, r * 3));
        for (int i = 0; i < steps; i++) {
            double a = i * Math.PI * 2 / steps;
            dot(c, ox + (int) Math.round(Math.cos(a) * r), oy + (int) Math.round(Math.sin(a) * r), 0, color);
        }
    }

    // ------------------------------------------------------------------ radar / camera / network / manual

    private void drawRadar(DrawContext c, int mx, int my) {
        int x0 = cx();
        int y0 = cy();
        int lw0 = radarListW();
        button(c, find("raoff"), "ALL RADARS OFF", 0xFF7A2323, mx, my, !radars.isEmpty());
        button(c, find("raon"), "ALL RADARS ON", 0xFF1F7A3E, mx, my, !radars.isEmpty());
        if (radars.isEmpty()) {
            text(c, "NO RADARS LINKED", x0, y0 + 24, 0xFFF2C14E);
            text(c, "Right-click a Radar with the Signal", x0, y0 + 38, 0xFFB8C4D0);
            text(c, "Linker, then right-click this Laptop.", x0, y0 + 50, 0xFFB8C4D0);
        }
        for (int i = 0; i < radars.size(); i++) {
            RadarInfo r = radars.get(i);
            int y = y0 + 20 + i * 16;
            rect(c, x0, y, lw0, 14, 0xFF151F2A);
            int col = !r.exists() ? 0xFF7A7A7A : !r.enabled() ? 0xFF8A97A6 : r.jammed() ? ((ticks / 4) % 2 == 0 ? 0xFFF2C14E : 0xFF8A6A20)
                    : r.alert() ? ((ticks / 6) % 2 == 0 ? 0xFFFF4040 : 0xFFB02020) : 0xFF4CD97B;
            rect(c, x0 + 3, y + 5, 5, 5, col);
            String name = !r.exists() ? "RADAR " + (i + 1) + "  OFFLINE"
                    : "RADAR " + (i + 1) + "  MK " + RadarScreen.roman(r.tier()) + (r.enabled() && r.jammed() ? "  JAMMED" : "");
            text(c, name, x0 + 12, y + 3, 0xFFE8EEF5);
            if (r.exists()) text(c, r.range() + "m", x0 + lw0 - 34 - textRenderer.getWidth(r.range() + "m") - 4, y + 3, 0xFF8FA3B8);
            button(c, find("rtog:" + i), r.enabled() ? "ON" : "OFF", r.enabled() ? 0xFF1F7A3E : 0xFF3A3E45, mx, my, r.exists());
        }
        // Combined scope centred on the laptop
        int maxRange = 64;
        for (RadarInfo r : radars) if (r.exists()) maxRange = Math.max(maxRange, r.range());
        int areaX = x0 + lw0 + 8;
        int areaW = cw() - lw0 - 8;
        int rad = Math.max(20, Math.min(areaW / 2 - 2, (bottom() - y0) / 2 - 2));
        int ox = areaX + areaW / 2;
        int oy = y0 + (bottom() - y0) / 2;
        rect(c, ox - rad, oy - rad, rad * 2, rad * 2, 0xFF07130B);
        for (int k = 1; k <= 3; k++) circleRaw(c, ox, oy, rad * k / 3, 0x802E8A50);
        double ang = ticks * 0.12;
        for (int k = 0; k < 8; k++) {
            double a = ang - k * 0.06;
            int alpha = 200 - k * 22;
            for (int i = 3; i < rad; i += 2) {
                int x = ox + (int) (Math.cos(a) * i);
                int y = oy + (int) (Math.sin(a) * i);
                c.fill(x, y, x + 1, y + 1, (alpha << 24) | 0x4CD97B);
            }
        }
        double scale = rad / (double) maxRange;
        for (com.ballisticops.network.RadarBlip b : blips) {
            int x = ox + (int) ((b.x() - laptopPos.getX()) * scale);
            int y = oy + (int) ((b.z() - laptopPos.getZ()) * scale);
            if ((x - ox) * (x - ox) + (y - oy) * (y - oy) > rad * rad) continue;
            heading(c, x, y, b, 10, b.color(true) & 0x90FFFFFF);
            c.fill(x - 2, y - 2, x + 2, y + 2, b.color((ticks / 5) % 2 == 0));
        }
        c.fill(ox - 1, oy - 1, ox + 2, oy + 2, 0xFFFFFFFF);
        centered(c, blips.isEmpty() ? "AIRSPACE CLEAR" : blips.size() + " CONTACT(S)", ox, oy + rad + 3 > bottom() - 9 ? bottom() - 9 : oy + rad + 3,
                blips.isEmpty() ? 0xFF4CD97B : 0xFFFF4040);
    }

    private void circleRaw(DrawContext c, int ox, int oy, int r, int color) {
        int steps = Math.max(24, r * 4);
        for (int i = 0; i < steps; i++) {
            double a = i * Math.PI * 2 / steps;
            int x = ox + (int) Math.round(Math.cos(a) * r);
            int y = oy + (int) Math.round(Math.sin(a) * r);
            c.fill(x, y, x + 1, y + 1, color);
        }
    }

    private void drawCamera(DrawContext c, int mx, int my) {
        int x0 = cx();
        int y0 = cy();
        text(c, "MISSILES IN FLIGHT", x0, y0 + 1, 0xFF7FA7C9);
        if (pads.isEmpty()) {
            noPads(c);
            return;
        }
        for (int i = 0; i < pads.size(); i++) {
            PadInfo p = pads.get(i);
            int y = y0 + 14 + i * 16;
            rect(c, x0, y, cw(), 13, 0xFF151F2A);
            boolean flying = p.missileId() >= 0;
            rect(c, x0 + 3, y + 4, 5, 5, flying ? ((ticks / 6) % 2 == 0 ? 0xFFFF4040 : 0xFF802020) : 0xFF3A3E45);
            String info = flying ? (p.eta() >= 0 ? "  -  IN FLIGHT, IMPACT " + (p.eta() + 19) / 20 + " s" : "  -  MISSILE IN FLIGHT")
                    : "  -  no missile in flight";
            text(c, trim("PAD " + (i + 1) + info, cw() - 62), x0 + 12, y + 3, flying ? 0xFFE8EEF5 : 0xFF8A97A6);
            button(c, find("watch:" + i), "WATCH", 0xFF1F6FB2, mx, my, flying);
        }
        text(c, "Live video in range, telemetry beyond it.", x0, bottom() - 22, 0xFF6F8296);
        text(c, "Sneak (SHIFT) to exit the camera.", x0, bottom() - 11, 0xFF6F8296);
    }

    private void drawNetwork(DrawContext c, int mx, int my) {
        int x0 = cx();
        int y0 = cy();
        text(c, "LAUNCH PADS (" + pads.size() + "/8)", x0, y0, 0xFF7FA7C9);
        for (int i = 0; i < pads.size(); i++) {
            PadInfo p = pads.get(i);
            int y = y0 + 12 + i * 14;
            rect(c, x0, y, cw(), 12, 0xFF151F2A);
            rect(c, x0 + 3, y + 4, 5, 5, statusColor(p));
            text(c, "PAD " + (i + 1), x0 + 12, y + 2, 0xFFE8EEF5);
            text(c, p.pos().getX() + ", " + p.pos().getY() + ", " + p.pos().getZ(), x0 + 50, y + 2, 0xFF8FA3B8);
            button(c, find("unlink:" + i), "UNLINK", 0xFF7A2323, mx, my, true);
        }
        int ry = y0 + 12 + pads.size() * 14;
        text(c, "RADARS (" + radars.size() + "/8)", x0, ry, 0xFF7FA7C9);
        for (int i = 0; i < radars.size(); i++) {
            RadarInfo r = radars.get(i);
            int y = ry + 12 + i * 14;
            rect(c, x0, y, cw(), 12, 0xFF151F2A);
            rect(c, x0 + 3, y + 4, 5, 5, r.exists() ? (r.enabled() ? 0xFF4CD97B : 0xFF8A97A6) : 0xFF7A7A7A);
            text(c, "RADAR " + (i + 1), x0 + 12, y + 2, 0xFFE8EEF5);
            text(c, r.pos().getX() + ", " + r.pos().getY() + ", " + r.pos().getZ(), x0 + 60, y + 2, 0xFF8FA3B8);
            button(c, find("unlinkr:" + i), "UNLINK", 0xFF7A2323, mx, my, true);
        }
    }

    private void drawManual(DrawContext c, int mx, int my) {
        String[] page = MANUAL[manualPage];
        text(c, page[0], cx(), cy() + 1, 0xFFF2C14E);
        int step = compact() ? 10 : 11;
        for (int i = 1; i < page.length; i++) text(c, page[i], cx(), cy() + 4 + i * step, 0xFFE8EEF5);
        button(c, find("prev"), "< PREV", 0xFF2A5D8A, mx, my, manualPage > 0);
        button(c, find("next"), "NEXT >", 0xFF2A5D8A, mx, my, manualPage < MANUAL.length - 1);
        centered(c, "Page " + (manualPage + 1) + "/" + MANUAL.length, wx + ww / 2, bottom() - 10, 0xFF8FA3B8);
    }

    private void drawRecon(DrawContext c, int mx, int my) {
        int x0 = cx();
        int y0 = cy();
        if (pads.isEmpty()) {
            noPads(c);
            return;
        }
        text(c, "STRIKES", x0, y0 + 1, 0xFF7FA7C9);
        for (int i = 0; i < pads.size(); i++) {
            Hit h = find("rsel:" + i);
            if (h == null || h.y() + h.h() > bottom()) continue;
            PadInfo p = pads.get(i);
            rect(c, h.x(), h.y(), h.w(), h.h(), i == reconSel ? 0xFF22496E : h.contains(mx, my) ? 0xFF1C2E40 : 0xFF151F2A);
            int ty = h.y() + (h.h() - 8) / 2;
            text(c, "PAD " + (i + 1), h.x() + 4, ty, 0xFFE8EEF5);
            String st = p.recon() ? "IMAGE" : "-";
            text(c, st, h.x() + h.w() - textRenderer.getWidth(st) - 3, ty, p.recon() ? 0xFF4CD97B : 0xFF6F8296);
        }
        rect(c, x0 + listW() + 3, y0, 1, bottom() - y0, 0xFF2C3A4A);
        int px = panelX();
        int pw = panelW();
        int areaH = bottom() - y0;
        if (reconSel < 0) {
            text(c, "Select a pad to download the satellite", px, y0 + 12, 0xFFB8C4D0);
            text(c, "images of its last strike.", px, y0 + 23, 0xFFB8C4D0);
            return;
        }
        if (recon == null) {
            text(c, "DOWNLOADING" + ".".repeat((ticks / 5) % 4), px, y0 + 12, 0xFFF2C14E);
            return;
        }
        if (!recon.available() || reconBefore == null || reconAfter == null) {
            text(c, "NO STRIKE IMAGES FOR THIS PAD YET", px, y0 + 12, 0xFFF2C14E);
            text(c, "Images are taken after each impact", px, y0 + 24, 0xFF8A97A6);
            text(c, "(kept until the world is closed).", px, y0 + 35, 0xFF8A97A6);
            return;
        }
        int size = Math.max(24, Math.min((pw - 6) / 2, areaH - 22));
        int ix1 = px;
        int ix2 = px + size + 6;
        int iy = y0 + 11;
        text(c, "BEFORE", ix1, y0 + 1, 0xFF8FA3B8);
        text(c, "AFTER", ix2, y0 + 1, 0xFFFF7A3D);
        drawImage(c, reconBefore, recon.size(), ix1, iy, size);
        drawImage(c, reconAfter, recon.size(), ix2, iy, size);
        String info = recon.label() + "  @ " + recon.center().getX() + " / " + recon.center().getZ() + "  (1 px = " + recon.blocksPerPixel() + " m)";
        text(c, trim(info, pw), px, iy + size + 3, 0xFF6F8296);
    }

    private void drawImage(DrawContext c, int[] img, int n, int x, int y, int size) {
        rect(c, x - 1, y - 1, size + 2, size + 2, 0xFF2C3A4A);
        if (img.length < n * n) return;
        for (int row = 0; row < n; row++) {
            int y1 = y + row * size / n;
            int y2 = y + (row + 1) * size / n;
            if (y2 <= y1) continue;
            int start = 0;
            int color = img[row * n];
            for (int col = 1; col <= n; col++) {
                int cc = col < n ? img[row * n + col] : 0x01000000;
                if (cc != color) {
                    int x1 = x + start * size / n;
                    int x2 = x + col * size / n;
                    if (x2 > x1) c.fill(x1, y1, x2, y2, color);
                    start = col;
                    color = cc;
                }
            }
        }
        int mid = size / 2;
        c.fill(x + mid - 4, y + mid, x + mid + 5, y + mid + 1, 0x90FF3030);
        c.fill(x + mid, y + mid - 4, x + mid + 1, y + mid + 5, 0x90FF3030);
    }

    private void drawTaskbar(DrawContext c, int mx, int my) {
        int ty = sy + sh - TASKBAR;
        rect(c, sx, ty, sw, TASKBAR, 0xE80D1116);
        rect(c, sx, ty, sw, 1, 0xFF2C3A4A);
        Hit home = find("home");
        if (home != null && home.contains(mx, my)) rect(c, home.x(), home.y(), home.w(), home.h(), 0x33FFFFFF);
        rect(c, sx + 4, ty + 4, 6, 6, 0xFF39C0FF);
        text(c, "Start", sx + 14, ty + 3, 0xFFFFFFFF);
        if (app != APP_DESKTOP) {
            rect(c, sx + 56, ty + 1, 100, TASKBAR - 1, 0xFF1C2E40);
            rect(c, sx + 56, ty + TASKBAR - 2, 100, 1, 0xFF39C0FF);
            text(c, APP_NAMES[app], sx + 60, ty + 3, 0xFFE8EEF5);
        }
        String clock = clock();
        text(c, clock, sx + sw - textRenderer.getWidth(clock) - 5, ty + 3, 0xFFE8EEF5);
        String net = "PADS " + pads.size() + "  RDR " + radars.size();
        text(c, net, sx + sw - textRenderer.getWidth(clock) - textRenderer.getWidth(net) - 14, ty + 3, 0xFF7FA7C9);
    }

    private void drawToast(DrawContext c) {
        int w = textRenderer.getWidth(toast) + 16;
        int x = sx + (sw - w) / 2;
        int y = sy + 4;
        rect(c, x, y, w, 15, 0xF0101820);
        border(c, x, y, w, 15, 0xFF39C0FF);
        centered(c, toast, x + w / 2, y + 4, 0xFFFFFFFF);
    }

    // ------------------------------------------------------------------ small helpers

    private String clock() {
        if (this.client == null || this.client.world == null) return "--:--";
        long t = (this.client.world.getTimeOfDay() + 6000L) % 24000L;
        int h = (int) (t / 1000L);
        int m = (int) ((t % 1000L) * 60L / 1000L);
        return String.format("%02d:%02d", h, m);
    }

    private static String statusText(PadInfo p) {
        return switch (p.status()) {
            case PadInfo.OFFLINE -> "OFFLINE";
            case PadInfo.EMPTY -> "NO MISSILE";
            case PadInfo.NO_TARGET -> "AWAITING TARGET";
            case PadInfo.READY -> "READY";
            case PadInfo.COUNTDOWN -> "COUNTDOWN T-" + (p.countdown() + 19) / 20;
            case PadInfo.LAUNCHED -> "LAUNCHED - PAD COOLING";
            case PadInfo.NO_FUEL -> "NO FUEL - NEEDS A FUEL TANK";
            case PadInfo.FUELING -> "FUELING " + p.fuelPercent() + "%";
            case PadInfo.SCHEDULED -> "SCHEDULED - LAUNCH IN " + (p.scheduled() + 19) / 20 + " s";
            default -> "UNKNOWN";
        };
    }

    private static int statusColor(PadInfo p) {
        return switch (p.status()) {
            case PadInfo.OFFLINE -> 0xFF7A7A7A;
            case PadInfo.EMPTY -> 0xFF8A97A6;
            case PadInfo.NO_TARGET -> 0xFFF2C14E;
            case PadInfo.READY -> 0xFF4CD97B;
            case PadInfo.COUNTDOWN -> 0xFFFF7A3D;
            case PadInfo.LAUNCHED -> 0xFF39C0FF;
            case PadInfo.NO_FUEL -> 0xFFFF7A3D;
            case PadInfo.FUELING -> 0xFFF2C14E;
            case PadInfo.SCHEDULED -> 0xFFFF7A3D;
            default -> 0xFFFFFFFF;
        };
    }

    private void button(DrawContext c, Hit h, String label, int color, int mx, int my, boolean enabled) {
        if (h == null) return;
        int col = !enabled ? 0xFF2A2F36 : h.contains(mx, my) ? brighten(color) : color;
        rect(c, h.x(), h.y(), h.w(), h.h(), col);
        rect(c, h.x(), h.y(), h.w(), 1, 0x33FFFFFF);
        rect(c, h.x(), h.y() + h.h() - 1, h.w(), 1, 0x55000000);
        centered(c, label, h.x() + h.w() / 2, h.y() + (h.h() - 8) / 2, enabled ? 0xFFFFFFFF : 0xFF6B7480);
    }

    private void rect(DrawContext c, int x, int y, int w, int h, int color) {
        c.fill(x, y, x + w, y + h, color);
    }

    private void border(DrawContext c, int x, int y, int w, int h, int color) {
        rect(c, x, y, w, 1, color);
        rect(c, x, y + h - 1, w, 1, color);
        rect(c, x, y, 1, h, color);
        rect(c, x + w - 1, y, 1, h, color);
    }

    private void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(this.textRenderer, s, x, y, color, false);
    }

    private void centered(DrawContext c, String s, int centerX, int y, int color) {
        text(c, s, centerX - textRenderer.getWidth(s) / 2, y, color);
    }

    private static int brighten(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, ((argb >> 16) & 0xFF) + 30);
        int g = Math.min(255, ((argb >> 8) & 0xFF) + 30);
        int b = Math.min(255, (argb & 0xFF) + 30);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lerpColor(int from, int to, float t) {
        int a = (int) (((from >>> 24) & 0xFF) + (((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t);
        int r = (int) (((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t);
        int g = (int) (((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t);
        int b = (int) ((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
