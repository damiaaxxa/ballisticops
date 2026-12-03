package com.ballisticops.network;

import com.ballisticops.block.LaptopBlockEntity;
import com.ballisticops.block.LaunchPadBlockEntity;
import com.ballisticops.block.RadarBlock;
import com.ballisticops.block.RadarBlockEntity;
import com.ballisticops.missile.MissileEntity;
import com.ballisticops.missile.MissileTier;
import com.ballisticops.missile.ReconStore;
import com.ballisticops.registry.ModSounds;
import com.ballisticops.util.Fx;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Server side of the laptop: builds the data snapshot and executes the buttons. */
public final class LaptopService {
    private LaptopService() {
    }

    public static void open(ServerWorld world, BlockPos laptop, ServerPlayerEntity player) {
        send(world, laptop, player, true, "");
        Fx.soundTo(player, ModSounds.LAPTOP_BOOT, laptop.getX() + 0.5, laptop.getY() + 0.5, laptop.getZ() + 0.5, 0.7f, 1.0f);
    }

    public static void send(ServerWorld world, BlockPos laptop, ServerPlayerEntity player, boolean open, String message) {
        if (!(world.getBlockEntity(laptop) instanceof LaptopBlockEntity be)) return;
        List<PadInfo> pads = new ArrayList<>();
        for (BlockPos pad : be.links()) pads.add(padInfo(world, pad));
        List<RadarInfo> radars = new ArrayList<>();
        List<RadarBlip> blips = new ArrayList<>();
        it.unimi.dsi.fastutil.ints.IntOpenHashSet ids = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
        for (BlockPos r : be.radars()) {
            if (world.getBlockEntity(r) instanceof RadarBlockEntity rb) {
                radars.add(new RadarInfo(r, true, rb.tier(), RadarBlock.rangeFor(rb.tier()), rb.isEnabled(), rb.isAlert(), rb.blips().size(),
                        rb.isJammed()));
                for (RadarBlip b : rb.blips()) if (blips.size() < 64 && ids.add(b.id())) blips.add(b);
            } else {
                radars.add(new RadarInfo(r, false, 0, 0, false, false, 0, false));
            }
        }
        List<BlockPos> draftPads = new ArrayList<>(be.drafts().keySet());
        List<String> draftTexts = new ArrayList<>();
        for (BlockPos p : draftPads) draftTexts.add(be.drafts().get(p));
        ServerPlayNetworking.send(player, new LaptopDataPayload(laptop, open, message, pads, radars, blips,
                new ArrayList<>(be.history()), draftPads, draftTexts));
    }

    private static PadInfo padInfo(ServerWorld world, BlockPos pad) {
        if (!(world.getBlockEntity(pad) instanceof LaunchPadBlockEntity be)) {
            return new PadInfo(pad, -1, false, BlockPos.ORIGIN, PadInfo.OFFLINE, 0, List.of(), -1, 0, 0, -1, BlockPos.ORIGIN, 0, false);
        }
        MissileEntity m = be.missile(world);
        int eta = -1;
        BlockPos impact = BlockPos.ORIGIN;
        int flight = 0;
        int id = -1;
        if (m != null) {
            id = m.getId();
            eta = m.eta();
            flight = m.flags();
            if (m.aimPoint() != null) impact = BlockPos.ofFloored(m.aimPoint());
        }
        return new PadInfo(pad, be.tier, be.target != null, be.target == null ? BlockPos.ORIGIN : be.target,
                be.status(), Math.max(0, be.countdown), new ArrayList<>(be.route()), id, be.fuelPercent(), be.scheduledTicks(),
                eta, impact, flight, ReconStore.get(world, pad) != null);
    }

    private static void sendRecon(ServerWorld world, ServerPlayerEntity player, BlockPos pad) {
        ReconStore.Image img = ReconStore.get(world, pad);
        if (img == null) {
            ServerPlayNetworking.send(player, ReconPayload.none(pad));
            return;
        }
        ServerPlayNetworking.send(player, new ReconPayload(pad, true, img.center(), img.size(), img.blocksPerPixel(), img.label(),
                img.time(), img.before(), img.after()));
    }

    /** Range check: null if OK, otherwise the error message. */
    private static String rangeProblem(LaunchPadBlockEntity pad, BlockPos target) {
        MissileTier t = pad.loaded();
        if (t == null) return null;
        double d = pad.plannedDistance(target);
        if (d > t.range) return "OUT OF RANGE: " + (int) d + " m (max " + t.range + " m for " + t.shortName + ")";
        return null;
    }

    public static void handle(LaptopActionPayload a, ServerPlayerEntity player) {
        if (!(player.getEntityWorld() instanceof ServerWorld world)) return;
        BlockPos laptopPos = a.laptop();
        if (player.squaredDistanceTo(Vec3d.ofCenter(laptopPos)) > 12 * 12) return;
        if (!(world.getBlockEntity(laptopPos) instanceof LaptopBlockEntity laptop)) return;

        if (com.ballisticops.missile.Emp.disabled(world, laptopPos) && a.action() != LaptopActionPayload.REFRESH) {
            send(world, laptopPos, player, false, "EMP DAMAGE - SYSTEM REBOOTING (" + com.ballisticops.missile.Emp.secondsLeft(world, laptopPos) + " s)");
            return;
        }
        String msg = "";
        int action = a.action();
        BlockPos target = a.pad();
        switch (action) {
            case LaptopActionPayload.REFRESH -> {
            }
            case LaptopActionPayload.SAVE_DRAFT -> {
                laptop.setDraft(target, a.text());
                return;
            }
            case LaptopActionPayload.CLEAR_HISTORY -> {
                laptop.clearHistory();
                msg = "History cleared";
            }
            case LaptopActionPayload.RADARS_ALL_OFF, LaptopActionPayload.RADARS_ALL_ON -> {
                boolean on = action == LaptopActionPayload.RADARS_ALL_ON;
                int n = 0;
                for (BlockPos r : laptop.radars()) {
                    if (world.getBlockEntity(r) instanceof RadarBlockEntity rb) {
                        rb.setEnabled(on);
                        n++;
                    }
                }
                msg = n == 0 ? "No radars linked" : (on ? "ALL RADARS ONLINE (" + n + ")" : "ALL RADARS OFFLINE (" + n + ") - safe corridor open");
            }
            case LaptopActionPayload.RADAR_TOGGLE -> {
                if (!laptop.radars().contains(target)) msg = "That radar is not linked";
                else if (world.getBlockEntity(target) instanceof RadarBlockEntity rb) {
                    rb.setEnabled(!rb.isEnabled());
                    msg = rb.isEnabled() ? "Radar online" : "Radar offline";
                } else msg = "Radar offline";
            }
            case LaptopActionPayload.UNLINK_RADAR -> {
                laptop.removeRadar(target);
                msg = "Radar unlinked";
            }
            case LaptopActionPayload.RECON -> {
                if (laptop.links().contains(target)) sendRecon(world, player, target);
                return;
            }
            case LaptopActionPayload.SALVO -> {
                int delay = Math.max(0, Math.min(600, a.x())) * 20;
                int n = 0;
                int stagger = 0;
                String problem = null;
                for (BlockPos p : laptop.links()) {
                    if (!(world.getBlockEntity(p) instanceof LaunchPadBlockEntity pad)) continue;
                    if (pad.status() != PadInfo.READY) continue;
                    String rp = rangeProblem(pad, pad.target);
                    if (rp != null) {
                        problem = rp;
                        continue;
                    }
                    if (pad.schedule(world, delay + stagger)) {
                        n++;
                        stagger += 10;
                    }
                }
                msg = n == 0 ? (problem != null ? problem : "No pad is ready (missile + fuel + target)")
                        : "SALVO: " + n + " missile(s) " + (delay > 0 ? "in " + delay / 20 + " s" : "launching");
            }
            default -> msg = padAction(world, laptop, a);
        }
        send(world, laptopPos, player, false, msg);
    }

    private static String padAction(ServerWorld world, LaptopBlockEntity laptop, LaptopActionPayload a) {
        BlockPos padPos = a.pad();
        if (!laptop.links().contains(padPos)) return "That launch pad is not linked";
        if (a.action() == LaptopActionPayload.UNLINK) {
            laptop.removeLink(padPos);
            return "Launch pad unlinked";
        }
        if (!(world.getBlockEntity(padPos) instanceof LaunchPadBlockEntity pad)) return "Launch pad offline";
        switch (a.action()) {
            case LaptopActionPayload.SET_TARGET -> {
                BlockPos t = clampTarget(world, a);
                pad.setTarget(t);
                laptop.addHistory(t);
                com.ballisticops.missile.MissileEntity flying = pad.missile(world);
                if (flying != null && flying.getTier() == com.ballisticops.missile.MissileTier.CRUISE) {
                    // 0.5: cruise missiles can be sent somewhere else while they fly
                    flying.retarget(t);
                    return "CRUISE MISSILE RE-TARGETED: " + t.getX() + " " + t.getY() + " " + t.getZ();
                }
                return "Target locked: " + t.getX() + " " + t.getY() + " " + t.getZ();
            }
            case LaptopActionPayload.STRIKE -> {
                com.ballisticops.missile.MissileEntity flying = pad.missile(world);
                if (flying == null) return "No missile in flight";
                flying.confirmStrike();
                return "ATTACK CONFIRMED";
            }
            case LaptopActionPayload.SET_ROUTE -> {
                List<BlockPos> route = new ArrayList<>();
                for (BlockPos p : a.route()) {
                    if (route.size() >= LaunchPadBlockEntity.MAX_WAYPOINTS) break;
                    route.add(new BlockPos(MathHelper.clamp(p.getX(), -29_999_000, 29_999_000), 0,
                            MathHelper.clamp(p.getZ(), -29_999_000, 29_999_000)));
                }
                pad.setRoute(route);
                return route.isEmpty() ? "Route cleared - direct flight" : "Route updated: " + route.size() + " waypoint(s)";
            }
            case LaptopActionPayload.LAUNCH -> {
                BlockPos t = clampTarget(world, a);
                String rp = rangeProblem(pad, t);
                if (rp != null) return rp;
                pad.setTarget(t);
                laptop.addHistory(t);
                int delay = 0;
                try {
                    delay = a.text().isEmpty() ? 0 : Math.max(0, Math.min(600, Integer.parseInt(a.text()))) * 20;
                } catch (NumberFormatException ignored) {
                }
                if (pad.schedule(world, delay)) {
                    return delay > 0 ? "LAUNCH SCHEDULED: T-" + delay / 20 + " s" : "LAUNCH SEQUENCE STARTED";
                }
                return failure(pad);
            }
            case LaptopActionPayload.ABORT -> {
                pad.abortCountdown(world);
                return "Launch aborted";
            }
            default -> {
                return "";
            }
        }
    }

    private static BlockPos clampTarget(ServerWorld world, LaptopActionPayload a) {
        int x = MathHelper.clamp(a.x(), -29_999_000, 29_999_000);
        int z = MathHelper.clamp(a.z(), -29_999_000, 29_999_000);
        int y = MathHelper.clamp(a.y(), world.getBottomY(), world.getTopYInclusive());
        return new BlockPos(x, y, z);
    }

    private static String failure(LaunchPadBlockEntity pad) {
        return switch (pad.status()) {
            case PadInfo.EMPTY -> "No missile loaded on that pad";
            case PadInfo.NO_TARGET -> "Set a target first";
            case PadInfo.COUNTDOWN -> "Countdown already running";
            case PadInfo.LAUNCHED -> "The pad is still cooling down";
            case PadInfo.NO_FUEL -> "No fuel: place a filled Fuel Tank next to the pad";
            case PadInfo.FUELING -> "Still fueling, wait a moment";
            case PadInfo.SCHEDULED -> "Launch already scheduled";
            default -> "Launch pad not ready";
        };
    }
}
