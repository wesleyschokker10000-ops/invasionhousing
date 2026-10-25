package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.Zone;
import nl.invasion.housing.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Reception: pick a zone (with its pros and cons) before browsing free rooms. */
public final class ZoneMenu extends Menu {

    public ZoneMenu(InvasionHousing plugin, Player player) {
        super(plugin, player, 4, plugin.messages().get("gui.zones.title"));
    }

    @Override
    protected void build() {
        var m = plugin.messages();
        int slot = 10;
        for (Zone zone : plugin.zones().all().values()) {
            if (slot > 25) break;
            if (slot == 17) slot = 19;
            List<Room> rooms = plugin.zones().rooms(zone);
            long free = rooms.stream().filter(r -> !r.isRented()).count();
            boolean allowed = plugin.zones().mayRent(player, zone);
            double cheapest = rooms.stream().filter(r -> !r.isRented()).mapToDouble(r -> plugin.zones().price(r)).min().orElse(-1);

            List<String> lore = new ArrayList<>(plugin.zones().describe(zone));
            lore.add("");
            lore.addAll(m.rawList("gui.zones.stats"));
            lore.addAll(m.rawList(!allowed ? "gui.zones.locked" : free == 0 ? "gui.zones.full" : "gui.zones.click"));
            ItemStack item = Items.of(allowed ? zone.icon : Material.BARRIER, zone.display, lore,
                    "free", free, "total", rooms.size(),
                    "from", cheapest < 0 ? "-" : plugin.economy().format(cheapest), "days", plugin.settings().periodDays);
            set(slot++, item, e -> {
                if (!allowed) {
                    plugin.messages().send(player, "zone.no-permission", "zone_mm", zone.display);
                    return;
                }
                new RoomListMenu(plugin, player, zone, 0).open();
            });
        }
        set(31, Items.of(Material.ARROW, m.raw("gui.back"), List.of()), e -> new ReceptionMenu(plugin, player).open());
        fill();
    }
}
