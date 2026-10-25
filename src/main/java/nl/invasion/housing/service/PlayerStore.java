package nl.invasion.housing.service;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.config.Messages;
import nl.invasion.housing.model.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public final class PlayerStore {

    private final InvasionHousing plugin;
    private final Map<UUID, PlayerData> players = new HashMap<>();

    public PlayerStore(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    public void load() throws SQLException {
        for (var e : plugin.database().loadPlayers().entrySet()) {
            try {
                players.put(e.getKey(), PlayerData.fromYaml(e.getKey(), e.getValue()));
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Kon spelerdata van " + e.getKey() + " niet laden", ex);
            }
        }
    }

    public PlayerData get(UUID uuid) {
        return players.computeIfAbsent(uuid, PlayerData::new);
    }

    public Collection<PlayerData> all() {
        return players.values();
    }

    public void save(PlayerData d) {
        plugin.database().savePlayer(d.uuid(), d.toYaml());
    }

    /** Sends a MiniMessage line now if online, otherwise on next join. */
    public void notify(UUID uuid, String miniMessage) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            p.sendMessage(Messages.parse(plugin.messages().raw("prefix") + miniMessage));
            return;
        }
        PlayerData d = get(uuid);
        d.pendingMessages().add(miniMessage);
        save(d);
    }

    public void deliverPending(Player p) {
        PlayerData d = get(p.getUniqueId());
        boolean changed = !p.getName().equals(d.lastName());
        d.lastName(p.getName());
        if (!d.pendingMessages().isEmpty()) {
            for (String m : d.pendingMessages()) p.sendMessage(Messages.parse(plugin.messages().raw("prefix") + m));
            d.pendingMessages().clear();
            changed = true;
        }
        if (changed) save(d);
    }
}
