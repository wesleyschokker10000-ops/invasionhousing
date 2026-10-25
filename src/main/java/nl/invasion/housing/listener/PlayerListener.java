package nl.invasion.housing.listener;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerListener implements Listener {

    private final InvasionHousing plugin;

    public PlayerListener(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            plugin.players().deliverPending(p);
            Room room = plugin.rooms().rentedBy(p.getUniqueId());
            if (room != null) {
                long left = room.paidUntil() - System.currentTimeMillis();
                if (!plugin.settings().warnings.isEmpty() && left <= plugin.settings().warnings.get(0)) {
                    plugin.messages().send(p, "join.expiring",
                            "left", Text.duration(left), "price", plugin.economy().format(plugin.zones().price(room)));
                }
            }
            int parcels = plugin.reception().parcelsOf(p.getUniqueId()).size();
            if (parcels > 0) plugin.messages().send(p, "join.parcels", "count", parcels);
        }, 40L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.npcs().onQuit(event.getPlayer());
    }
}
