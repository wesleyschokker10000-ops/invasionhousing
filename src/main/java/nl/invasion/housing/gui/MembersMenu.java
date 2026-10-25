package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.RoomPerm;
import nl.invasion.housing.util.Items;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Players with access to the room and their role; click a head to edit permissions. */
public final class MembersMenu extends RoomMenu {

    public MembersMenu(InvasionHousing plugin, Player player, Room room) {
        super(plugin, player, 4, plugin.messages().get("gui.members.title"), room);
    }

    @Override
    protected RoomPerm required() {
        return RoomPerm.MANAGE;
    }

    @Override
    protected void build() {
        var m = plugin.messages();
        int slot = 0;
        for (Map.Entry<UUID, ? extends Set<RoomPerm>> entry : new ArrayList<>(room.members().entrySet())) {
            if (slot >= 27) break;
            UUID member = entry.getKey();
            String name = plugin.actions().nameOf(member);
            boolean editable = plugin.actions().canEdit(room, player.getUniqueId(), member);
            List<String> lore = new ArrayList<>(m.rawList("gui.members.member.lore"));
            for (RoomPerm perm : RoomPerm.values()) {
                lore.add(m.raw(entry.getValue().contains(perm) ? "gui.members.perm-on" : "gui.members.perm-off")
                        .replace("<perm>", m.raw("perm." + perm.key() + ".short")));
            }
            lore.add("");
            lore.add(m.raw(editable ? "gui.members.member.click" : "gui.members.member.locked"));
            ItemStack head = Items.of(Material.PLAYER_HEAD, m.raw("gui.members.member.name"), lore,
                    "player", name, "role_mm", plugin.actions().roleName(entry.getValue()));
            if (head.getItemMeta() instanceof SkullMeta skull) {
                skull.setOwningPlayer(Bukkit.getOfflinePlayer(member));
                head.setItemMeta(skull);
            }
            set(slot++, head, editable ? e -> new MemberEditMenu(plugin, player, room, member).open() : null);
        }
        if (room.members().isEmpty()) set(13, Items.of(Material.GRAY_DYE, m.raw("gui.members.empty"), m.rawList("gui.members.empty-lore")));

        int max = plugin.zones().maxMembers(room);
        boolean full = room.members().size() >= max;
        set(31, Items.of(full ? Material.BARRIER : Material.LIME_DYE, m.raw(full ? "gui.members.full" : "gui.members.add.name"),
                m.rawList("gui.members.add.lore"), "count", room.members().size(), "max", max,
                "role_mm", plugin.settings().role(plugin.settings().defaultRole).display()),
                full ? null : e -> plugin.actions().askAddMember(player, room));
        set(27, Items.of(Material.ARROW, m.raw("gui.back"), List.of()), e -> new MainMenu(plugin, player, room).open());
        fill();
    }
}
