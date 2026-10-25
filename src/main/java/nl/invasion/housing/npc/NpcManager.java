package nl.invasion.housing.npc;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.gui.MainMenu;
import nl.invasion.housing.gui.ReceptionMenu;
import nl.invasion.housing.model.Room;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Reception NPCs (always there) and the personal room NPC, which appears while the renter is inside
 * their room. Also tracks which room each player is standing in.
 */
public final class NpcManager {

    private final InvasionHousing plugin;
    private final NpcBackend backend;
    private final Set<String> receptionKeys = new HashSet<>();
    private final Map<UUID, String> presence = new HashMap<>();
    private final Map<String, BukkitTask> despawnTasks = new HashMap<>();
    private boolean receptionsSpawned;

    public NpcManager(InvasionHousing plugin, NpcBackend backend) {
        this.plugin = plugin;
        this.backend = backend;
    }

    public String backendName() {
        return backend instanceof FancyNpcBackend ? "FancyNpcs" : "Vanilla (villager)";
    }

    private static String roomKey(Room room) {
        return "ih_room_" + room.id();
    }

    /** Runs every 10 ticks. */
    public void tick() {
        if (!receptionsSpawned && backend.ready()) spawnReceptions();
        backend.tick();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Room now = plugin.rooms().at(p.getLocation());
            String nowId = now == null ? null : now.id();
            String before = presence.get(p.getUniqueId());
            if (java.util.Objects.equals(before, nowId)) continue;
            if (nowId == null) presence.remove(p.getUniqueId());
            else presence.put(p.getUniqueId(), nowId);
            if (before != null) onLeave(p, plugin.rooms().get(before));
            if (now != null) onEnter(p, now);
        }
    }

    private void onEnter(Player p, Room room) {
        if (!p.getUniqueId().equals(room.renter())) return;
        p.showTitle(net.kyori.adventure.title.Title.title(
                plugin.messages().get("enter.title", "room", room.displayName()),
                plugin.messages().get("enter.subtitle", "left",
                        nl.invasion.housing.util.Text.duration(room.paidUntil() - System.currentTimeMillis()))));
        BukkitTask t = despawnTasks.remove(room.id());
        if (t != null) t.cancel();
        spawnRoomNpc(room);
    }

    private void onLeave(Player p, Room room) {
        if (room == null) return;
        if (room.id().equals(plugin.placement().sessionRoom(p.getUniqueId()))) {
            plugin.placement().cancel(p, true);
        }
        if (!p.getUniqueId().equals(room.renter())) return;
        scheduleDespawn(room);
    }

    public void onQuit(Player p) {
        String id = presence.remove(p.getUniqueId());
        Room room = plugin.rooms().get(id);
        if (room != null && p.getUniqueId().equals(room.renter())) scheduleDespawn(room);
    }

    private void scheduleDespawn(Room room) {
        BukkitTask old = despawnTasks.remove(room.id());
        if (old != null) old.cancel();
        despawnTasks.put(room.id(), Bukkit.getScheduler().runTaskLater(plugin, () -> {
            despawnTasks.remove(room.id());
            removeRoomNpc(room);
        }, plugin.settings().roomNpcDespawnSeconds * 20L + 1));
    }

    public Room presenceRoom(UUID uuid) {
        return plugin.rooms().get(presence.get(uuid));
    }

    // ------------------------------------------------------------------ room npc

    public void spawnRoomNpc(Room room) {
        if (!plugin.zones().roomNpc(room) || room.npcLocation() == null || !backend.ready()) return;
        String key = roomKey(room);
        if (backend.exists(key)) return;
        backend.spawn(key, room.npcLocation(), plugin.settings().roomNpcName, plugin.settings().roomNpcSkin, clicker -> {
            var perms = room.perms(clicker.getUniqueId());
            boolean menu = clicker.getUniqueId().equals(room.renter()) || perms.contains(nl.invasion.housing.model.RoomPerm.MANAGE)
                    || perms.contains(nl.invasion.housing.model.RoomPerm.FURNISH) || perms.contains(nl.invasion.housing.model.RoomPerm.STORAGE);
            if (menu) new MainMenu(plugin, clicker, room).open();
            else if (room.isMember(clicker.getUniqueId())) plugin.messages().send(clicker, "npc.member");
            else plugin.messages().send(clicker, "npc.not-yours");
        });
    }

    public void removeRoomNpc(Room room) {
        BukkitTask t = despawnTasks.remove(room.id());
        if (t != null) t.cancel();
        backend.remove(roomKey(room));
    }

    // ------------------------------------------------------------------ reception npcs

    public void spawnReceptions() {
        if (!backend.ready()) return;
        for (String key : receptionKeys) backend.remove(key);
        receptionKeys.clear();
        for (Map.Entry<String, Location> e : plugin.reception().receptions().entrySet()) {
            String key = "ih_reception_" + e.getKey();
            backend.spawn(key, e.getValue(), plugin.settings().receptionName, plugin.settings().receptionSkin,
                    clicker -> new ReceptionMenu(plugin, clicker).open());
            receptionKeys.add(key);
        }
        receptionsSpawned = true;
    }

    public void shutdown() {
        despawnTasks.values().forEach(BukkitTask::cancel);
        despawnTasks.clear();
        backend.removeAll();
    }
}
