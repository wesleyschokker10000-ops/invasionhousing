package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.config.UpgradeDef;
import nl.invasion.housing.config.UpgradeType;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

public final class UpgradeMenu extends RoomMenu {

    private static final int[] SLOTS = {10, 11, 12, 14, 15, 16};


    public UpgradeMenu(InvasionHousing plugin, Player player, Room room) {
        super(plugin, player, 3, plugin.messages().get("gui.upgrade.title"), room);
    }

    @Override
    protected boolean ownerOnly() {
        return true;
    }

    @Override
    protected void build() {
        var m = plugin.messages();
        UpgradeType[] types = UpgradeType.values();
        for (int i = 0; i < types.length && i < SLOTS.length; i++) {
            UpgradeType type = types[i];
            UpgradeDef def = plugin.settings().upgrade(type);
            int level = plugin.upgrades().level(player.getUniqueId(), type);
            boolean max = level >= def.maxLevel();
            String now = describe(type, def.level(level));
            String next = max ? "-" : describe(type, def.level(level + 1));
            set(SLOTS[i], Items.of(def.icon, def.display, m.rawList(max ? "gui.upgrade.lore-max" : "gui.upgrade.lore"),
                    "level", level, "max", def.maxLevel(), "now", now, "next", next,
                    "price", max ? "-" : plugin.economy().format(def.level(level + 1).cost())),
                    e -> plugin.actions().buyUpgrade(player, type, () -> new UpgradeMenu(plugin, player, room).open()));
        }
        set(22, Items.of(Material.ARROW, m.raw("gui.back"), List.of()), e -> new MainMenu(plugin, player, room).open());
        fill();
    }

    private String describe(UpgradeType type, UpgradeDef.Level l) {
        int v = (int) l.value();
        return plugin.messages().raw("upgrade.describe." + type.key)
                .replace("<value>", String.valueOf(v))
                .replace("<antibreak>", l.antiBreak() ? plugin.messages().raw("upgrade.describe.antibreak") : "");
    }
}
