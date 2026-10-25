package nl.invasion.housing.service;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.BlockPos;
import nl.invasion.housing.model.Box;
import nl.invasion.housing.model.FurnitureVariant;
import nl.invasion.housing.model.PlacedFurniture;
import nl.invasion.housing.model.Room;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Light;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public final class RoomManager {

    private final InvasionHousing plugin;
    private final Map<String, Room> rooms = new LinkedHashMap<>();
    private final Map<String, Map<Long, List<Room>>> index = new HashMap<>();

    public RoomManager(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    public void load() throws SQLException {
        rooms.clear();
        Map<String, List<ItemStack[]>> storage = plugin.database().loadStorage();
        for (var e : plugin.database().loadRooms().entrySet()) {
            try {
                Room r = Room.fromYaml(e.getKey(), e.getValue());
                List<ItemStack[]> pages = storage.get(r.id());
                if (pages != null) r.storage().addAll(pages);
                rooms.put(r.id().toLowerCase(Locale.ROOT), r);
            } catch (Exception ex) {
                plugin.getLogger().log(Level.SEVERE, "Kon kamer " + e.getKey() + " niet laden", ex);
            }
        }
        reindex();
    }

    // ------------------------------------------------------------------ lookup

    public Collection<Room> all() {
        return rooms.values();
    }

    public Room get(String id) {
        return id == null ? null : rooms.get(id.toLowerCase(Locale.ROOT));
    }

    public Room at(Location l) {
        if (l == null || l.getWorld() == null) return null;
        for (Room r : candidates(l.getWorld().getName(), l.getBlockX(), l.getBlockZ())) if (r.contains(l)) return r;
        return null;
    }

    public Room atBlock(Block b) {
        for (Room r : candidates(b.getWorld().getName(), b.getX(), b.getZ()))
            if (r.containsBlock(b.getWorld(), b.getX(), b.getY(), b.getZ())) return r;
        return null;
    }

    public Room withDoor(Block b) {
        BlockPos p = BlockPos.of(b);
        for (Room r : candidates(b.getWorld().getName(), b.getX(), b.getZ())) if (r.isDoor(p)) return r;
        return null;
    }

    public Room withStorage(Block b) {
        BlockPos p = BlockPos.of(b);
        for (Room r : candidates(b.getWorld().getName(), b.getX(), b.getZ())) if (p.equals(r.storageBlock())) return r;
        return null;
    }

    // ------------------------------------------------------------------ chunk index

    private static long chunkKey(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xffffffffL);
    }

    private List<Room> candidates(String world, int x, int z) {
        Map<Long, List<Room>> w = index.get(world);
        if (w == null) return List.of();
        return w.getOrDefault(chunkKey(x >> 4, z >> 4), List.of());
    }

    /** Rebuilds the world/chunk -> rooms index; doors and storage may lie outside the bounds. */
    public void reindex() {
        index.clear();
        for (Room r : rooms.values()) {
            Map<Long, List<Room>> w = index.computeIfAbsent(r.world(), k -> new HashMap<>());
            java.util.Set<Long> keys = new java.util.HashSet<>();
            Box b = r.bounds();
            for (int cx = b.minX() >> 4; cx <= b.maxX() >> 4; cx++)
                for (int cz = b.minZ() >> 4; cz <= b.maxZ() >> 4; cz++) keys.add(chunkKey(cx, cz));
            for (BlockPos d : r.doors()) keys.add(chunkKey(d.x() >> 4, d.z() >> 4));
            if (r.storageBlock() != null) keys.add(chunkKey(r.storageBlock().x() >> 4, r.storageBlock().z() >> 4));
            for (long k : keys) w.computeIfAbsent(k, kk -> new ArrayList<>()).add(r);
        }
    }

    public Room rentedBy(UUID uuid) {
        for (Room r : rooms.values()) if (uuid.equals(r.renter())) return r;
        return null;
    }

    // ------------------------------------------------------------------ persistence

    public void add(Room r) {
        rooms.put(r.id().toLowerCase(Locale.ROOT), r);
        save(r);
    }

    public void save(Room r) {
        reindex();
        plugin.database().saveRoom(r.id(), r.toYaml());
        if (plugin.worldGuard() != null) {
            try {
                plugin.worldGuard().sync(r, plugin.settings());
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "WorldGuard sync mislukt voor " + r.id(), e);
            }
        }
    }

    public void saveStorage(Room r) {
        plugin.database().saveStorage(r.id(), r.storage());
    }

    public void delete(Room r) {
        rooms.remove(r.id().toLowerCase(Locale.ROOT));
        reindex();
        plugin.database().deleteRoom(r.id());
        plugin.schematics().deleteSnapshot(r.id());
        if (plugin.worldGuard() != null) plugin.worldGuard().remove(r);
    }

    // ------------------------------------------------------------------ world

    /**
     * Resets the room to its default snapshot and pastes all placed furniture again.
     * Also re-applies the light upgrade.
     */
    public void rebuild(Room room) {
        World w = room.bukkitWorld();
        if (w == null) return;
        Box b = room.bounds();
        clearEntities(room, w);
        try {
            if (!plugin.schematics().restoreSnapshot(room.id(), w, b)) {
                plugin.getLogger().warning("Kamer " + room.id() + " heeft geen snapshot; gebruik /ih room snapshot " + room.id());
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Snapshot herstellen mislukt voor " + room.id(), e);
        }
        for (PlacedFurniture pf : room.furniture()) {
            FurnitureVariant v = plugin.catalog().variant(pf.variantId());
            if (v == null) {
                plugin.getLogger().warning("Onbekend meubel " + pf.variantId() + " in kamer " + room.id());
                continue;
            }
            try {
                plugin.schematics().paste(w, v.schematic, room.toWorld(pf.lx(), pf.ly(), pf.lz()),
                        room.toWorldRotation(pf.rotation()));
            } catch (Exception e) {
                plugin.getLogger().log(Level.SEVERE, "Meubel " + v.id + " plakken mislukt in " + room.id(), e);
            }
        }
        // FAWE may finish the paste slightly later; place lights afterwards.
        Bukkit.getScheduler().runTaskLater(plugin, () -> applyLight(room), 3L);
    }

    private void clearEntities(Room room, World w) {
        Box b = room.bounds();
        BoundingBox bb = new BoundingBox(b.minX(), b.minY(), b.minZ(), b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1);
        for (Entity e : w.getNearbyEntities(bb)) {
            if (e instanceof Player) continue;
            if (e.getPersistentDataContainer().getKeys().stream().anyMatch(k -> k.getNamespace().equals("invasionhousing"))) continue;
            e.remove();
        }
    }

    private void applyLight(Room room) {
        if (!room.isRented()) return;
        int level = plugin.zones().lightLevel(room);
        if (level <= 0) return;
        World w = room.bukkitWorld();
        if (w == null) return;
        Box b = room.bounds();
        for (int x = b.minX() + 1; x <= b.maxX() - 1; x += 4) {
            for (int z = b.minZ() + 1; z <= b.maxZ() - 1; z += 4) {
                for (int y = b.maxY(); y > b.minY(); y--) {
                    Block block = w.getBlockAt(x, y, z);
                    if (!block.getType().isAir()) continue;
                    Block above = block.getRelative(0, 1, 0);
                    if (y == b.maxY() || !above.getType().isAir()) {
                        if (isProtectedSpot(room, BlockPos.of(block))) break;
                        block.setType(Material.LIGHT, false);
                        if (block.getBlockData() instanceof Light light) {
                            light.setLevel(level);
                            block.setBlockData(light, false);
                        }
                        break;
                    }
                }
            }
        }
    }

    /** Door, storage block and NPC spot may never be covered by furniture or lights. */
    public boolean isProtectedSpot(Room room, BlockPos p) {
        if (room.isDoor(p) || p.equals(room.storageBlock())) return true;
        Location npc = room.npcLocation();
        if (npc != null) {
            BlockPos n = BlockPos.of(npc);
            return p.equals(n) || p.equals(n.add(0, 1, 0));
        }
        return false;
    }

    /** Teleports everyone standing in the room to its exit. */
    public void evacuate(Room room) {
        Location exit = room.exitLocation();
        if (exit == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) if (room.contains(p.getLocation())) p.teleport(exit);
    }
}
