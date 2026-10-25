package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Category;
import nl.invasion.housing.model.FurnitureVariant;
import nl.invasion.housing.model.PlacedFurniture;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.RoomPerm;
import nl.invasion.housing.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Category overview: one active variant per category. */
public final class FurnitureMenu extends RoomMenu {

    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};


    public FurnitureMenu(InvasionHousing plugin, Player player, Room room) {
        super(plugin, player, 5, plugin.messages().get("gui.furniture.title"), room);
    }

    @Override
    protected RoomPerm required() {
        return RoomPerm.FURNISH;
    }

    @Override
    protected void build() {
        var m = plugin.messages();
        int i = 0;
        for (Category c : plugin.catalog().categories().values()) {
            if (i >= SLOTS.length) break;
            PlacedFurniture placed = room.furnitureIn(c.id());
            FurnitureVariant pv = placed == null ? null : plugin.catalog().variant(placed.variantId());
            int count = plugin.catalog().inCategory(c.id()).size();
            var saved = plugin.players().get(room.renter()).layout().get(c.id());
            FurnitureVariant sv = saved == null ? null : plugin.catalog().variant(saved.variantId());
            String lore = placed != null ? "gui.furniture.cat-placed" : sv != null ? "gui.furniture.cat-missing" : "gui.furniture.cat-empty";
            var item = Items.of(c.icon(), c.display(), m.rawList(lore),
                    "item_mm", pv != null ? pv.display : sv != null ? sv.display : "?", "count", count);
            if (placed != null) Items.glow(item);
            set(SLOTS[i++], item, e -> new VariantMenu(plugin, player, room, c).open());
        }
        set(40, Items.of(Material.ITEM_FRAME, m.raw("gui.furniture.slots.name"), m.rawList("gui.furniture.slots.lore"),
                "used", room.furniture().size(), "slots", plugin.zones().slots(room)));
        set(36, Items.of(Material.ARROW, m.raw("gui.back"), List.of()), e -> new MainMenu(plugin, player, room).open());
        fill();
    }
}
