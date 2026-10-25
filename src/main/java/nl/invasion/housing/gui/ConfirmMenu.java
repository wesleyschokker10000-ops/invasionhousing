package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class ConfirmMenu extends Menu {

    private final ItemStack info;
    private final Runnable onYes;
    private final Runnable onNo;

    public ConfirmMenu(InvasionHousing plugin, Player player, ItemStack info, Runnable onYes, Runnable onNo) {
        super(plugin, player, 3, plugin.messages().get("gui.confirm.title"));
        this.info = info;
        this.onYes = onYes;
        this.onNo = onNo;
    }

    @Override
    protected void build() {
        set(13, info);
        set(11, Items.of(Material.LIME_CONCRETE, plugin.messages().raw("gui.confirm.confirm"), List.of()), e -> {
            player.closeInventory();
            onYes.run();
        });
        set(15, Items.of(Material.RED_CONCRETE, plugin.messages().raw("gui.confirm.cancel"), List.of()), e -> {
            if (onNo != null) onNo.run();
            else player.closeInventory();
        });
        fill();
    }
}
