package nl.invasion.housing.service;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Parcel;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class ReceptionService {

    private final InvasionHousing plugin;
    private final List<Parcel> parcels = new ArrayList<>();
    private final Map<String, Location> receptions = new LinkedHashMap<>();
    private final File file;

    public ReceptionService(InvasionHousing plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "receptions.yml");
    }

    public void load() throws SQLException {
        parcels.clear();
        parcels.addAll(plugin.database().loadParcels());
        receptions.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("receptions");
        if (s != null) {
            for (String id : s.getKeys(false)) {
                Location l = s.getLocation(id);
                if (l != null) receptions.put(id.toLowerCase(Locale.ROOT), l);
            }
        }
    }

    private void saveReceptions() {
        YamlConfiguration y = new YamlConfiguration();
        for (var e : receptions.entrySet()) y.set("receptions." + e.getKey(), e.getValue());
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Kon receptions.yml niet opslaan: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ receptions

    public Map<String, Location> receptions() {
        return receptions;
    }

    public void setReception(String id, Location l) {
        receptions.put(id.toLowerCase(Locale.ROOT), l);
        saveReceptions();
        plugin.npcs().spawnReceptions();
    }

    public boolean removeReception(String id) {
        if (receptions.remove(id.toLowerCase(Locale.ROOT)) == null) return false;
        saveReceptions();
        plugin.npcs().spawnReceptions();
        return true;
    }

    // ------------------------------------------------------------------ parcels

    public void createParcel(UUID owner, String roomName, ItemStack[] items) {
        long now = System.currentTimeMillis();
        Parcel p = new Parcel(-1, owner, roomName, now, now + plugin.settings().receptionHoldDays * 86_400_000L, items);
        p.id = plugin.database().insertParcel(p);
        parcels.add(p);
    }

    public List<Parcel> parcelsOf(UUID owner) {
        List<Parcel> out = new ArrayList<>();
        for (Parcel p : parcels) if (p.owner.equals(owner)) out.add(p);
        out.sort(Comparator.comparingLong(p -> p.created));
        return out;
    }

    /** Gives as much as fits; returns true when the parcel is now empty. */
    public boolean claim(Player player, Parcel parcel) {
        List<ItemStack> left = new ArrayList<>();
        for (ItemStack i : parcel.items) {
            if (i == null || i.isEmpty()) continue;
            left.addAll(player.getInventory().addItem(i.clone()).values());
        }
        if (left.isEmpty()) {
            parcels.remove(parcel);
            plugin.database().deleteParcel(parcel.id);
            return true;
        }
        parcel.items = left.toArray(ItemStack[]::new);
        plugin.database().updateParcel(parcel);
        return false;
    }

    public void purgeExpired() {
        long now = System.currentTimeMillis();
        for (Iterator<Parcel> it = parcels.iterator(); it.hasNext(); ) {
            Parcel p = it.next();
            if (p.expires <= now) {
                it.remove();
                plugin.database().deleteParcel(p.id);
            } else if (!p.warned && p.expires - now <= 86_400_000L) {
                p.warned = true;
                plugin.database().markParcelWarned(p.id);
                plugin.players().notify(p.owner, plugin.messages().raw("reception.parcel-expiring")
                        .replace("<left>", nl.invasion.housing.util.Text.duration(p.expires - now)));
            }
        }
    }
}
