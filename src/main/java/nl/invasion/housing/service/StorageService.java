package nl.invasion.housing.service;

import nl.invasion.housing.gui.StorageMenu;
import nl.invasion.housing.model.Room;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;

/** Tracks who has a room safe open, so only one viewer at a time and we can close it on expiry. */
public final class StorageService {

    private final Map<String, StorageMenu> open = new HashMap<>();

    public void register(Room room, StorageMenu menu) {
        open.put(room.id(), menu);
    }

    public void unregister(Room room, StorageMenu menu) {
        open.remove(room.id(), menu);
    }

    public boolean isOpenedByOther(Room room, Player p) {
        StorageMenu m = open.get(room.id());
        return m != null && !m.viewer().getUniqueId().equals(p.getUniqueId());
    }

    public void closeViewers(Room room) {
        StorageMenu m = open.get(room.id());
        if (m != null) m.forceClose();
    }

    public void closeAll() {
        for (StorageMenu m : open.values().toArray(StorageMenu[]::new)) m.forceClose();
    }
}
