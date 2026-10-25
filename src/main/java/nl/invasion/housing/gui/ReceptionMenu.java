package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Parcel;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.util.Items;
import nl.invasion.housing.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Reception desk: collect parcels from expired rooms, browse free rooms, open your own room. */
public final class ReceptionMenu extends Menu {

    public ReceptionMenu(InvasionHousing plugin, Player player) {
        super(plugin, player, 6, plugin.messages().get("gui.reception.title"));
    }

    @Override
    protected void build() {
        var m = plugin.messages();
        List<Parcel> parcels = plugin.reception().parcelsOf(player.getUniqueId());
        int slot = 0;
        for (Parcel p : parcels) {
            if (slot >= 45) break;
            set(slot++, Items.of(Material.CHEST_MINECART, m.raw("gui.reception.parcel.name"), m.rawList("gui.reception.parcel.lore"),
                    "room", p.roomName, "items", p.itemCount(), "left", Text.duration(p.expires - System.currentTimeMillis())),
                    e -> {
                        boolean empty = plugin.reception().claim(player, p);
                        plugin.messages().send(player, empty ? "reception.claimed" : "reception.claimed-partial");
                        refresh();
                    });
        }
        if (parcels.isEmpty()) set(22, Items.of(Material.MINECART, m.raw("gui.reception.no-parcels"), List.of()));

        set(48, Items.of(Material.OAK_DOOR, m.raw("gui.reception.rooms.name"), m.rawList("gui.reception.rooms.lore"),
                "free", plugin.rooms().all().stream().filter(r -> !r.isRented()).count()),
                e -> new ZoneMenu(plugin, player).open());
        Room own = plugin.rooms().rentedBy(player.getUniqueId());
        if (own != null) {
            set(50, Items.of(Material.RED_BED, m.raw("gui.reception.own.name"), m.rawList("gui.reception.own.lore"),
                    "room", own.displayName(), "left", Text.duration(own.paidUntil() - System.currentTimeMillis())),
                    e -> new MainMenu(plugin, player, own).open());
        }
        fill();
    }
}
