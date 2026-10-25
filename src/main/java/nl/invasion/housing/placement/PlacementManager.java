package nl.invasion.housing.placement;

import net.kyori.adventure.title.Title;
import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.hook.SchematicService.Footprint;
import nl.invasion.housing.model.BlockPos;
import nl.invasion.housing.model.Box;
import nl.invasion.housing.model.FurnitureVariant;
import nl.invasion.housing.model.PlacedFurniture;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.RoomPerm;
import nl.invasion.housing.service.FurnitureService.Check;
import nl.invasion.housing.service.FurnitureService.Validation;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Material;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.RayTraceResult;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "Placement mode": the player looks where the furniture should go and sees a ghost of the real
 * blocks (client-side only) plus a particle outline (green = fits, red = doesn't). Left click
 * rotates, right click places, F (swap hands) cancels. In preview mode (furniture not owned yet)
 * right click opens the buy confirmation and places it after buying.
 */
public final class PlacementManager implements Listener {

    private static final class Session {
        final String roomId;
        final FurnitureVariant variant;
        final boolean preview;
        int rotation;
        BlockPos target;
        Validation validation;
        long lastClick;
        /** Ghost blocks currently shown to the player. */
        final Map<Location, BlockData> ghost = new HashMap<>();
        BlockPos ghostTarget;
        int ghostRotation = -1;
        long ghostSent;

        Session(String roomId, FurnitureVariant variant, int rotation, boolean preview) {
            this.roomId = roomId;
            this.variant = variant;
            this.rotation = rotation;
            this.preview = preview;
        }
    }

    private final InvasionHousing plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public PlacementManager(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    public void start(Player p, Room room, FurnitureVariant variant) {
        start(p, room, variant, false);
    }

    public void start(Player p, Room room, FurnitureVariant variant, boolean preview) {
        if (!room.can(p.getUniqueId(), RoomPerm.FURNISH) || (preview && !p.getUniqueId().equals(room.renter()))) {
            plugin.messages().send(p, "members.no-permission");
            return;
        }
        if (!room.contains(p.getLocation())) {
            plugin.messages().send(p, "place.must-be-inside");
            return;
        }
        if (plugin.furnitureService().footprint(variant, 0) == null) {
            plugin.messages().send(p, "place.no-schematic");
            return;
        }
        Session old = sessions.remove(p.getUniqueId());
        if (old != null) clearGhost(p, old);
        int rot = Math.floorMod(Math.round(p.getLocation().getYaw() / 90f) * 90 + 180, 360);
        sessions.put(p.getUniqueId(), new Session(room.id(), variant, rot, preview));
        p.closeInventory();
        plugin.messages().send(p, preview ? "place.start-preview" : "place.start", "item_mm", variant.display);
        p.showTitle(Title.title(plugin.messages().get(preview ? "place.title-preview" : "place.title", "item_mm", variant.display),
                plugin.messages().get("place.subtitle"),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
    }

    public boolean inSession(UUID uuid) {
        return sessions.containsKey(uuid);
    }

    public String sessionRoom(UUID uuid) {
        Session s = sessions.get(uuid);
        return s == null ? null : s.roomId;
    }

    public void cancel(Player p, boolean notify) {
        Session s = sessions.remove(p.getUniqueId());
        if (s == null) return;
        clearGhost(p, s);
        if (notify) plugin.messages().send(p, "place.cancelled");
    }

    public void cancelFor(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) cancel(p, true);
        else sessions.remove(uuid);
    }

    public void cancelAll() {
        for (UUID id : sessions.keySet().toArray(UUID[]::new)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) cancel(p, false);
        }
        sessions.clear();
    }

    /** Runs every 3 ticks. */
    public void tick() {
        for (var it = sessions.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            Session s = e.getValue();
            Room room = plugin.rooms().get(s.roomId);
            if (p == null || room == null || !room.can(p.getUniqueId(), RoomPerm.FURNISH)) {
                if (p != null) clearGhost(p, s);
                it.remove();
                continue;
            }
            Block targetBlock = aim(p, room, s);
            if (targetBlock == null) {
                s.target = null;
                s.validation = null;
                clearGhost(p, s);
                plugin.messages().actionBar(p, "place.bar-look");
                continue;
            }
            s.target = BlockPos.of(targetBlock);
            s.validation = plugin.furnitureService().validate(room, s.variant, s.target, s.rotation);
            if (s.validation.box() != null) {
                outline(p, s.validation.box(), s.validation.ok());
                showGhost(p, s, room);
            } else {
                clearGhost(p, s);
            }
            plugin.messages().actionBar(p, s.validation.ok() ? (s.preview ? "place.bar-ok-preview" : "place.bar-ok")
                    : "place.bar-" + reasonKey(s.validation.result()));
        }
    }

    /**
     * The empty block just in front of what the player looks at. Blocks of the piece being moved or
     * replaced (same category) are looked through, so it can be put back on the same spot instead
     * of on top of itself.
     */
    private Block aim(Player p, Room room, Session s) {
        PlacedFurniture current = room.furnitureIn(s.variant.category);
        Box ignore = current == null ? null : plugin.furnitureService().boxOf(room, current);
        Location eye = p.getEyeLocation();
        // precise hitboxes (beds, carpets, slabs) instead of whole cells
        RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), plugin.settings().placementMaxDistance,
                FluidCollisionMode.NEVER, true,
                b -> b.getType() != Material.LIGHT && (ignore == null || !ignore.contains(b.getX(), b.getY(), b.getZ())));
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() == null) return null;
        return hit.getHitBlock().getRelative(hit.getHitBlockFace());
    }

    // ------------------------------------------------------------------ ghost preview

    private void showGhost(Player p, Session s, Room room) {
        long now = System.currentTimeMillis();
        boolean moved = !s.target.equals(s.ghostTarget) || s.rotation != s.ghostRotation;
        if (!moved && now - s.ghostSent < 2000) return; // periodic resend in case the client reset them
        Footprint fp = plugin.furnitureService().footprint(s.variant, s.rotation);
        World w = room.bukkitWorld();
        if (fp == null || w == null) return;
        Map<Location, BlockData> next = new HashMap<>();
        for (int i = 0; i < fp.offsets().size(); i++) {
            int[] o = fp.offsets().get(i);
            Block b = w.getBlockAt(s.target.x() + o[0], s.target.y() + o[1], s.target.z() + o[2]);
            if (!b.getType().isAir() || !room.bounds().contains(b.getX(), b.getY(), b.getZ())) continue;
            next.put(b.getLocation(), fp.blocks().get(i));
        }
        for (Location old : s.ghost.keySet()) {
            if (!next.containsKey(old)) p.sendBlockChange(old, old.getBlock().getBlockData());
        }
        for (var e : next.entrySet()) p.sendBlockChange(e.getKey(), e.getValue());
        s.ghost.clear();
        s.ghost.putAll(next);
        s.ghostTarget = s.target;
        s.ghostRotation = s.rotation;
        s.ghostSent = now;
    }

    private static void clearGhost(Player p, Session s) {
        for (Location l : s.ghost.keySet()) p.sendBlockChange(l, l.getBlock().getBlockData());
        s.ghost.clear();
        s.ghostTarget = null;
    }

    private static String reasonKey(Check c) {
        return switch (c) {
            case OUT_OF_ROOM -> "out";
            case OVERLAP -> "overlap";
            case NO_SLOTS -> "slots";
            case NO_SCHEMATIC -> "schematic";
            case ZONE -> "zone";
            default -> "blocked";
        };
    }

    private static void outline(Player p, Box b, boolean ok) {
        Particle.DustOptions dust = new Particle.DustOptions(ok ? Color.LIME : Color.RED, 0.7f);
        double x1 = b.minX(), y1 = b.minY(), z1 = b.minZ();
        double x2 = b.maxX() + 1, y2 = b.maxY() + 1, z2 = b.maxZ() + 1;
        double[][] edges = {
                {x1, y1, z1, x2, y1, z1}, {x1, y2, z1, x2, y2, z1}, {x1, y1, z2, x2, y1, z2}, {x1, y2, z2, x2, y2, z2},
                {x1, y1, z1, x1, y2, z1}, {x2, y1, z1, x2, y2, z1}, {x1, y1, z2, x1, y2, z2}, {x2, y1, z2, x2, y2, z2},
                {x1, y1, z1, x1, y1, z2}, {x2, y1, z1, x2, y1, z2}, {x1, y2, z1, x1, y2, z2}, {x2, y2, z1, x2, y2, z2},
        };
        for (double[] e : edges) {
            double len = Math.max(Math.abs(e[3] - e[0]), Math.max(Math.abs(e[4] - e[1]), Math.abs(e[5] - e[2])));
            int steps = Math.max(1, (int) Math.ceil(len / 0.33));
            for (int i = 0; i <= steps; i++) {
                double t = (double) i / steps;
                p.spawnParticle(Particle.DUST, e[0] + (e[3] - e[0]) * t, e[1] + (e[4] - e[1]) * t,
                        e[2] + (e[5] - e[2]) * t, 1, 0, 0, 0, 0, dust);
            }
        }
    }

    // ------------------------------------------------------------------ controls

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Session s = sessions.get(event.getPlayer().getUniqueId());
        if (s == null || event.getAction() == Action.PHYSICAL) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        long now = System.currentTimeMillis();
        if (now - s.lastClick < 200) return;
        s.lastClick = now;
        Player p = event.getPlayer();

        if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) {
            s.rotation = (s.rotation + 90) % 360;
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
            return;
        }
        Room room = plugin.rooms().get(s.roomId);
        if (room == null || s.target == null) {
            plugin.messages().send(p, "place.look-at-block");
            return;
        }
        Validation check = plugin.furnitureService().validate(room, s.variant, s.target, s.rotation);
        if (!check.ok()) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1f);
            plugin.messages().send(p, "place.fail-" + reasonKey(check.result()));
            return;
        }
        BlockPos target = s.target;
        int rotation = s.rotation;
        if (s.preview) {
            // keep the spot, buy first, then place exactly there
            cancel(p, false);
            plugin.actions().buyFurniture(p, s.variant,
                    () -> finish(p, room, s.variant, target, rotation),
                    () -> plugin.messages().send(p, "place.cancelled"));
            return;
        }
        cancel(p, false);
        finish(p, room, s.variant, target, rotation);
    }

    private void finish(Player p, Room room, FurnitureVariant v, BlockPos target, int rotation) {
        Validation result = plugin.furnitureService().place(room, p, v, target, rotation);
        if (result.ok()) {
            p.playSound(p.getLocation(), Sound.BLOCK_WOOD_PLACE, 1f, 1f);
            plugin.messages().send(p, "place.done", "item_mm", v.display);
        } else {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1f);
            plugin.messages().send(p, "place.fail-" + reasonKey(result.result()));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        if (sessions.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (!sessions.containsKey(event.getPlayer().getUniqueId())) return;
        event.setCancelled(true);
        cancel(event.getPlayer(), true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer().getUniqueId());
    }
}
