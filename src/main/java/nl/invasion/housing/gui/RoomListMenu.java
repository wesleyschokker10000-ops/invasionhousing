package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Box;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.Zone;
import nl.invasion.housing.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Comparator;
import java.util.List;

/** Free rooms, cheapest first. */
public final class RoomListMenu extends Menu {

    private final int page;
    private final Zone zone;

    public RoomListMenu(InvasionHousing plugin, Player player, Zone zone, int page) {
        super(plugin, player, 6, plugin.messages().get("gui.rooms.title", "zone_mm", zone.display));
        this.zone = zone;
        this.page = page;
    }

    @Override
    protected void build() {
        var m = plugin.messages();
        List<Room> free = plugin.zones().rooms(zone).stream().filter(r -> !r.isRented())
                .filter(r -> plugin.schematics().snapshotFile(r.id()).exists())
                .sorted(Comparator.comparingDouble((Room r) -> r.price()).thenComparing(Room::id)).toList();
        int from = page * 45;
        for (int i = from; i < free.size() && i < from + 45; i++) {
            Room r = free.get(i);
            Box b = r.bounds();
            set(i - from, Items.of(Material.OAK_DOOR, m.raw("gui.rooms.room.name"), m.rawList("gui.rooms.room.lore"),
                    "room", r.displayName(), "price", plugin.economy().format(plugin.zones().price(r)), "days", plugin.settings().periodDays,
                    "size", (b.maxX() - b.minX() + 1) + "x" + (b.maxZ() - b.minZ() + 1)),
                    e -> plugin.actions().confirmRent(player, r));
        }
        if (free.isEmpty()) set(22, Items.of(Material.BARRIER, m.raw("gui.rooms.none"), List.of()));
        if (page > 0) set(45, Items.of(Material.ARROW, m.raw("gui.prev-page"), List.of()), e -> new RoomListMenu(plugin, player, zone, page - 1).open());
        set(49, Items.of(Material.ARROW, m.raw("gui.back"), List.of()), e -> new ZoneMenu(plugin, player).open());
        if (from + 45 < free.size()) set(53, Items.of(Material.ARROW, m.raw("gui.next-page"), List.of()), e -> new RoomListMenu(plugin, player, zone, page + 1).open());
        fill();
    }
}
