package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.config.Settings.Role;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.RoomPerm;
import nl.invasion.housing.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Edit one member: pick a role preset (top row) or toggle single permissions (middle row),
 * or remove them from the room.
 */
public final class MemberEditMenu extends RoomMenu {

    private final UUID member;

    public MemberEditMenu(InvasionHousing plugin, Player player, Room room, UUID member) {
        super(plugin, player, 4, plugin.messages().get("gui.member-edit.title", "player", plugin.actions().nameOf(member)), room);
        this.member = member;
    }

    @Override
    protected RoomPerm required() {
        return RoomPerm.MANAGE;
    }

    @Override
    protected void build() {
        var m = plugin.messages();
        if (!room.isMember(member)) {
            new MembersMenu(plugin, player, room).open();
            return;
        }
        Set<RoomPerm> perms = room.perms(member);

        // role presets
        int slot = 0;
        for (Role role : plugin.settings().roles.values()) {
            if (slot >= 9) break;
            boolean active = role.perms().equals(perms);
            boolean grantable = !role.perms().contains(RoomPerm.MANAGE)
                    || plugin.actions().canGrant(room, player.getUniqueId(), RoomPerm.MANAGE);
            StringBuilder list = new StringBuilder();
            for (RoomPerm p : role.perms()) {
                if (list.length() > 0) list.append(", ");
                list.append(m.raw("perm." + p.key() + ".short"));
            }
            ItemStack item = Items.of(grantable ? role.icon() : Material.BARRIER, role.display(),
                    m.rawList(active ? "gui.member-edit.role-active" : grantable ? "gui.member-edit.role" : "gui.member-edit.role-locked"),
                    "perms_mm", list.length() == 0 ? "-" : list.toString());
            if (active) Items.glow(item);
            set(slot++, item, active || !grantable ? null : e -> {
                plugin.actions().setRole(player, room, member, role.id());
                refresh();
            });
        }

        // single permissions
        RoomPerm[] all = RoomPerm.values();
        for (int i = 0; i < all.length; i++) {
            RoomPerm perm = all[i];
            boolean on = perms.contains(perm);
            boolean grantable = plugin.actions().canGrant(room, player.getUniqueId(), perm);
            ItemStack item = Items.of(!grantable ? Material.BARRIER : on ? Material.LIME_DYE : Material.GRAY_DYE,
                    m.raw("perm." + perm.key() + ".name"),
                    m.rawList(!grantable ? "gui.member-edit.perm-locked" : on ? "gui.member-edit.perm-on" : "gui.member-edit.perm-off"),
                    "desc_mm", m.raw("perm." + perm.key() + ".desc"));
            set(11 + i, item, grantable ? e -> {
                plugin.actions().togglePerm(player, room, member, perm);
                refresh();
            } : null);
        }

        set(27, Items.of(Material.ARROW, m.raw("gui.back"), List.of()), e -> new MembersMenu(plugin, player, room).open());
        set(35, Items.of(Material.LAVA_BUCKET, m.raw("gui.member-edit.remove"), List.of(), "player", plugin.actions().nameOf(member)),
                e -> new ConfirmMenu(plugin, player,
                        Items.of(Material.BARRIER, m.raw("gui.members.remove-confirm"), List.of(), "player", plugin.actions().nameOf(member)),
                        () -> {
                            plugin.actions().removeMember(player, room, member);
                            new MembersMenu(plugin, player, room).open();
                        },
                        () -> new MemberEditMenu(plugin, player, room, member).open()).open());
        fill();
    }
}
