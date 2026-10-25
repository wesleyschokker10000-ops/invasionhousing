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
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** All variants of one category: buy, place, move or remove. */
public final class VariantMenu extends RoomMenu {

    private final Category category;

    public VariantMenu(InvasionHousing plugin, Player player, Room room, Category category) {
        super(plugin, player, 6, plugin.messages().get("gui.variant.title", "category_mm", category.display()), room);
        this.category = category;
    }

    @Override
    protected RoomPerm required() {
        return RoomPerm.FURNISH;
    }

    @Override
    protected void build() {
        var m = plugin.messages();
        PlacedFurniture placed = room.furnitureIn(category.id());
        int slot = 0;
        for (FurnitureVariant v : plugin.catalog().inCategory(category.id())) {
            if (slot >= 45) break;
            boolean owns = plugin.catalog().ownsForRoom(room, v);
            boolean isPlaced = placed != null && placed.variantId().equals(v.id);
            String zoneBlock = plugin.zones().blockReason(room, v);
            String state = isPlaced ? "placed" : zoneBlock != null ? "zone" : owns ? "owned"
                    : (!v.buyable || (v.permission != null && !v.permission.isEmpty())) ? "locked"
                    : isOwner() ? "buy" : "owner-buys";
            List<String> lore = new ArrayList<>(v.lore);
            lore.addAll(m.rawList("gui.variant.lore-" + state));
            ItemStack item = Items.of(zoneBlock != null ? Material.BARRIER : v.icon, v.display, lore,
                    "price", plugin.economy().format(v.price), "tier", v.tier, "zone_mm", plugin.zones().of(room).display);
            if (isPlaced) Items.glow(item);
            set(slot++, item, e -> {
                switch (state) {
                    case "placed" -> {
                        if (e.isRightClick()) {
                            plugin.furnitureService().remove(room, category.id());
                            plugin.messages().send(player, "furniture.removed", "item_mm", v.display);
                            refresh();
                        } else plugin.placement().start(player, room, v);
                    }
                    case "owned" -> plugin.placement().start(player, room, v);
                    case "buy" -> {
                        if (e.isShiftClick()) plugin.placement().start(player, room, v, true);
                        else plugin.actions().buyFurniture(player, v, () -> new VariantMenu(plugin, player, room, category).open());
                    }
                    case "owner-buys" -> plugin.messages().send(player, "furniture.owner-buys");
                    case "zone" -> plugin.messages().send(player, zoneBlock, "zone_mm", plugin.zones().of(room).display,
                            "tier", plugin.zones().of(room).maxFurnitureTier);
                    default -> plugin.messages().send(player, "furniture.not-buyable");
                }
            });
        }
        if (slot == 0) set(22, Items.of(Material.BARRIER, m.raw("gui.variant.empty"), List.of()));
        set(45, Items.of(Material.ARROW, m.raw("gui.back"), List.of()), e -> new FurnitureMenu(plugin, player, room).open());
        if (placed != null) {
            set(49, Items.of(Material.LAVA_BUCKET, m.raw("gui.variant.remove"), List.of()), e -> {
                plugin.furnitureService().remove(room, category.id());
                plugin.messages().send(player, "furniture.removed-category");
                refresh();
            });
        }
        fill();
    }
}
