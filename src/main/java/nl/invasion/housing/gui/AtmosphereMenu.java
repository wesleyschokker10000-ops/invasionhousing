package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.config.Settings.AtmosphereEffect;
import nl.invasion.housing.model.PlayerData;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class AtmosphereMenu extends RoomMenu {


    public AtmosphereMenu(InvasionHousing plugin, Player player, Room room) {
        super(plugin, player, 3, plugin.messages().get("gui.atmosphere.title"), room);
    }

    @Override
    protected boolean ownerOnly() {
        return true;
    }

    @Override
    protected void build() {
        var m = plugin.messages();
        PlayerData d = plugin.players().get(player.getUniqueId());
        int unlocked = plugin.upgrades().atmosphereCount(player.getUniqueId());
        List<AtmosphereEffect> effects = plugin.settings().atmosphereEffects;
        for (int i = 0; i < effects.size() && i < 18; i++) {
            AtmosphereEffect fx = effects.get(i);
            boolean open = i < unlocked;
            boolean active = fx.id().equalsIgnoreCase(d.atmosphere());
            ItemStack item = Items.of(open ? fx.icon() : Material.GRAY_DYE, fx.display(),
                    m.rawList(active ? "gui.atmosphere.lore-active" : open ? "gui.atmosphere.lore-open" : "gui.atmosphere.lore-locked"));
            if (active) Items.glow(item);
            set(i, item, e -> {
                if (!open) {
                    plugin.messages().send(player, "atmosphere.locked");
                    return;
                }
                d.atmosphere(active ? null : fx.id());
                plugin.players().save(d);
                refresh();
            });
        }
        set(22, Items.of(Material.ARROW, m.raw("gui.back"), List.of()), e -> new MainMenu(plugin, player, room).open());
        fill();
    }
}
