package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.RoomPerm;
import nl.invasion.housing.util.Items;
import nl.invasion.housing.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Room overview (opened via /kamer or the room NPC). Members only see the buttons their
 * permissions allow; upgrades, atmosphere and leaving are for the renter.
 */
public final class MainMenu extends RoomMenu {

    public MainMenu(InvasionHousing plugin, Player player, Room room) {
        super(plugin, player, 3, plugin.messages().get("gui.main.title", "room", room.displayName()), room);
    }

    @Override
    protected void build() {
        var m = plugin.messages();
        long left = room.paidUntil() - System.currentTimeMillis();
        // members see whose room it is and their own role instead of the price
        set(4, Items.of(Material.OAK_SIGN, m.raw("gui.main.info.name"),
                m.rawList(isOwner() ? "gui.main.info.lore" : "gui.main.info.member-lore"),
                "room", room.displayName(), "id", room.id(),
                "price", plugin.economy().format(plugin.zones().price(room)), "days", plugin.settings().periodDays,
                "zone_mm", plugin.zones().of(room).display,
                "until", Text.date(room.paidUntil()), "left", Text.duration(left),
                "owner", plugin.actions().nameOf(room.renter()),
                "role_mm", plugin.actions().roleName(room.perms(player.getUniqueId()))));

        if (can(RoomPerm.MANAGE)) {
            set(10, Items.of(Material.EMERALD, m.raw("gui.main.extend.name"), m.rawList("gui.main.extend.lore"),
                    "price", plugin.economy().format(plugin.zones().price(room)), "days", plugin.settings().periodDays),
                    e -> {
                        plugin.rent().extend(player, room);
                        refresh();
                    });
        }
        if (can(RoomPerm.FURNISH)) {
            set(11, Items.of(Material.PAINTING, m.raw("gui.main.furnish.name"), m.rawList("gui.main.furnish.lore"),
                    "used", room.furniture().size(), "slots", plugin.zones().slots(room)),
                    e -> new FurnitureMenu(plugin, player, room).open());
        }
        if (can(RoomPerm.STORAGE)) {
            set(12, Items.of(Material.CHEST, m.raw("gui.main.storage.name"), m.rawList("gui.main.storage.lore"),
                    "rows", plugin.zones().storageRows(room),
                    "pages", plugin.zones().storagePages(room)),
                    e -> plugin.actions().openStorage(player, room, 0));
        }
        if (isOwner()) {
            set(13, Items.of(Material.ANVIL, m.raw("gui.main.upgrades.name"), m.rawList("gui.main.upgrades.lore")),
                    e -> new UpgradeMenu(plugin, player, room).open());
            set(14, Items.of(Material.AMETHYST_SHARD, m.raw("gui.main.atmosphere.name"), m.rawList("gui.main.atmosphere.lore")),
                    e -> new AtmosphereMenu(plugin, player, room).open());
        }
        if (can(RoomPerm.MANAGE)) {
            set(15, Items.of(Material.NAME_TAG, m.raw("gui.main.rename.name"), m.rawList("gui.main.rename.lore"),
                    "room", room.displayName()),
                    e -> plugin.actions().askRename(player, room));
            set(21, Items.of(Material.PLAYER_HEAD, m.raw("gui.main.members.name"), m.rawList("gui.main.members.lore"),
                    "count", room.members().size(), "max", plugin.zones().maxMembers(room)),
                    e -> new MembersMenu(plugin, player, room).open());
        }
        if (isOwner()) {
            set(16, Items.of(Material.BARRIER, m.raw("gui.main.leave.name"), m.rawList("gui.main.leave.lore"),
                    "refund", plugin.economy().format(plugin.rent().refundFor(room))),
                    e -> plugin.actions().confirmLeave(player));
        }
        set(22, Items.of(Material.DARK_OAK_DOOR, m.raw("gui.close"), List.of()), e -> player.closeInventory());
        fill();
    }
}
