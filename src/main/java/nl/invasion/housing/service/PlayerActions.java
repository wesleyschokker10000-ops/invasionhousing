package nl.invasion.housing.service;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.config.Messages;
import nl.invasion.housing.config.Settings;
import nl.invasion.housing.config.UpgradeDef;
import nl.invasion.housing.config.UpgradeType;
import nl.invasion.housing.gui.ConfirmMenu;
import nl.invasion.housing.gui.StorageMenu;
import nl.invasion.housing.model.FurnitureVariant;
import nl.invasion.housing.model.PlayerData;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.RoomPerm;
import nl.invasion.housing.util.Items;
import nl.invasion.housing.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.EnumSet;
import java.util.UUID;

/** Player-facing actions shared by commands, menus and NPCs. */
public final class PlayerActions {

    private final InvasionHousing plugin;

    public PlayerActions(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    private Messages m() {
        return plugin.messages();
    }

    public void confirmRent(Player p, Room room) {
        if (room.isRented()) {
            m().send(p, "rent.taken");
            return;
        }
        Room current = plugin.rooms().rentedBy(p.getUniqueId());
        if (current != null) {
            m().send(p, "rent.already", "room", current.displayName());
            return;
        }
        var zone = plugin.zones().of(room);
        if (!plugin.zones().mayRent(p, zone)) {
            m().send(p, "zone.no-permission", "zone_mm", zone.display);
            return;
        }
        var b = room.bounds();
        java.util.List<String> lore = new java.util.ArrayList<>(m().rawList("gui.rent.lore"));
        lore.addAll(plugin.zones().describe(zone));
        new ConfirmMenu(plugin, p, Items.of(Material.OAK_DOOR, m().raw("gui.rent.name"), lore,
                "room", room.displayName(), "price", plugin.economy().format(plugin.zones().price(room)),
                "days", plugin.settings().periodDays, "zone_mm", zone.display,
                "size", (b.maxX() - b.minX() + 1) + "x" + (b.maxZ() - b.minZ() + 1)),
                () -> plugin.rent().rent(p, room), null).open();
    }

    public void confirmLeave(Player p) {
        Room room = plugin.rooms().rentedBy(p.getUniqueId());
        if (room == null) {
            m().send(p, "no-room");
            return;
        }
        new ConfirmMenu(plugin, p, Items.of(Material.BARRIER, m().raw("gui.leave.name"), m().rawList("gui.leave.lore"),
                "room", room.displayName(), "refund", plugin.economy().format(plugin.rent().refundFor(room)),
                "days", plugin.settings().receptionHoldDays),
                () -> plugin.rent().leave(p), null).open();
    }

    public void rename(Player p, Room room, String input) {
        if (room == null || !room.can(p.getUniqueId(), RoomPerm.MANAGE)) {
            m().send(p, "no-room");
            return;
        }
        String name = Text.clean(input);
        if (name.isEmpty() || name.length() > plugin.settings().nameMaxLength) {
            m().send(p, "name.invalid", "max", plugin.settings().nameMaxLength);
            return;
        }
        room.customName(name);
        plugin.rooms().save(room);
        m().send(p, "name.success", "room", name);
    }

    public void askRename(Player p, Room room) {
        p.closeInventory();
        m().send(p, "name.prompt", "max", plugin.settings().nameMaxLength);
        plugin.chatPrompt().ask(p, text -> rename(p, room, text));
    }

    // ------------------------------------------------------------------ members

    /**
     * The room a player acts on with /kamer: their own, else the room they stand in (if they have
     * access), else the first room they are a member of.
     */
    public Room roomFor(Player p) {
        Room own = plugin.rooms().rentedBy(p.getUniqueId());
        if (own != null) return own;
        Room here = plugin.rooms().at(p.getLocation());
        if (here != null && here.hasAccess(p.getUniqueId())) return here;
        for (Room r : plugin.rooms().all()) if (r.isMember(p.getUniqueId())) return r;
        return null;
    }

    /** Renter edits anyone; a manager only members without the manage permission. */
    public boolean canEdit(Room room, UUID actor, UUID target) {
        if (actor.equals(target)) return false;
        if (actor.equals(room.renter())) return true;
        return room.can(actor, RoomPerm.MANAGE) && !room.perms(target).contains(RoomPerm.MANAGE);
    }

    /** Only the renter can hand out the manage permission. */
    public boolean canGrant(Room room, UUID actor, RoomPerm perm) {
        if (actor.equals(room.renter())) return true;
        return perm != RoomPerm.MANAGE && room.can(actor, RoomPerm.MANAGE);
    }

    private boolean mayManage(Player p, Room room) {
        if (room == null || !room.isRented()) {
            m().send(p, "no-room");
            return false;
        }
        if (!room.can(p.getUniqueId(), RoomPerm.MANAGE)) {
            m().send(p, "members.no-permission");
            return false;
        }
        return true;
    }

    public void askAddMember(Player p, Room room) {
        if (!mayManage(p, room)) return;
        p.closeInventory();
        m().send(p, "members.prompt");
        plugin.chatPrompt().ask(p, text -> addMember(p, room, text.trim(), null));
    }

    /** @param roleId role preset to give, or null for members.default-role */
    public void addMember(Player p, Room room, String name, String roleId) {
        if (!mayManage(p, room)) return;
        Settings.Role role = plugin.settings().role(roleId == null ? plugin.settings().defaultRole : roleId);
        if (role == null) {
            m().send(p, "members.unknown-role", "roles", String.join(", ", plugin.settings().roles.keySet()));
            return;
        }
        OfflinePlayer target = Bukkit.getPlayerExact(name);
        if (target == null) target = Bukkit.getOfflinePlayerIfCached(name);
        if (target == null || (!target.isOnline() && !target.hasPlayedBefore())) {
            m().send(p, "members.unknown", "player", name);
            return;
        }
        if (target.getUniqueId().equals(p.getUniqueId()) || target.getUniqueId().equals(room.renter())) {
            m().send(p, "members.self");
            return;
        }
        if (room.isMember(target.getUniqueId())) {
            m().send(p, "members.already", "player", target.getName());
            return;
        }
        if (room.members().size() >= plugin.zones().maxMembers(room)) {
            m().send(p, "members.full", "max", plugin.zones().maxMembers(room));
            return;
        }
        EnumSet<RoomPerm> perms = role.perms().isEmpty() ? EnumSet.noneOf(RoomPerm.class) : EnumSet.copyOf(role.perms());
        if (!p.getUniqueId().equals(room.renter())) perms.remove(RoomPerm.MANAGE);
        room.members().put(target.getUniqueId(), perms);
        plugin.rooms().save(room);
        String roleName = roleName(perms);
        m().send(p, "members.added", "player", target.getName(), "role_mm", roleName);
        plugin.players().notify(target.getUniqueId(), m().raw("members.added-you")
                .replace("<player>", Text.escape(p.getName())).replace("<room>", Text.escape(room.displayName()))
                .replace("<role_mm>", roleName));
    }

    public void setRole(Player p, Room room, UUID member, String roleId) {
        Settings.Role role = plugin.settings().role(roleId);
        if (role == null) {
            m().send(p, "members.unknown-role", "roles", String.join(", ", plugin.settings().roles.keySet()));
            return;
        }
        EnumSet<RoomPerm> perms = role.perms().isEmpty() ? EnumSet.noneOf(RoomPerm.class) : EnumSet.copyOf(role.perms());
        setPerms(p, room, member, perms);
    }

    /** Replaces the member's permissions (after the edit rules). */
    public boolean setPerms(Player p, Room room, UUID member, EnumSet<RoomPerm> perms) {
        if (!mayManage(p, room)) return false;
        if (!room.isMember(member)) {
            m().send(p, "members.not-member", "player", nameOf(member));
            return false;
        }
        if (!canEdit(room, p.getUniqueId(), member)) {
            m().send(p, "members.cant-edit", "player", nameOf(member));
            return false;
        }
        if (perms.contains(RoomPerm.MANAGE) && !canGrant(room, p.getUniqueId(), RoomPerm.MANAGE)) {
            m().send(p, "members.cant-grant-manage");
            return false;
        }
        room.members().put(member, perms);
        plugin.rooms().save(room);
        String roleName = roleName(perms);
        m().send(p, "members.updated", "player", nameOf(member), "role_mm", roleName);
        plugin.players().notify(member, m().raw("members.updated-you")
                .replace("<room>", Text.escape(room.displayName())).replace("<role_mm>", roleName));
        if (!perms.contains(RoomPerm.FURNISH)) plugin.placement().cancelFor(member);
        return true;
    }

    public void togglePerm(Player p, Room room, UUID member, RoomPerm perm) {
        EnumSet<RoomPerm> perms = EnumSet.noneOf(RoomPerm.class);
        perms.addAll(room.perms(member));
        if (!perms.remove(perm)) perms.add(perm);
        setPerms(p, room, member, perms);
    }

    public void removeMember(Player p, Room room, UUID member) {
        if (!mayManage(p, room)) return;
        String name = nameOf(member);
        if (!room.isMember(member)) {
            m().send(p, "members.not-member", "player", name);
            return;
        }
        if (!canEdit(room, p.getUniqueId(), member)) {
            m().send(p, "members.cant-edit", "player", name);
            return;
        }
        room.members().remove(member);
        plugin.rooms().save(room);
        plugin.placement().cancelFor(member);
        m().send(p, "members.removed", "player", name);
        plugin.players().notify(member, m().raw("members.removed-you").replace("<room>", Text.escape(room.displayName())));
        // a removed member standing in the room is walked out
        Player online = Bukkit.getPlayer(member);
        if (online != null && room.contains(online.getLocation()) && room.exitLocation() != null) online.teleport(room.exitLocation());
    }

    /** Role display name if the permissions match a preset, otherwise "Aangepast" + the list. */
    public String roleName(java.util.Set<RoomPerm> perms) {
        Settings.Role r = plugin.settings().roleOf(perms);
        if (r != null) return r.display();
        StringBuilder sb = new StringBuilder();
        for (RoomPerm perm : perms) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(m().raw("perm." + perm.key() + ".short"));
        }
        return m().raw("members.custom-role").replace("<perms>", sb.length() == 0 ? "-" : sb.toString());
    }

    public UUID memberByName(Room room, String name) {
        for (UUID m : room.members().keySet()) if (name.equalsIgnoreCase(nameOf(m))) return m;
        return null;
    }

    public String nameOf(UUID uuid) {
        String n = Bukkit.getOfflinePlayer(uuid).getName();
        return n != null ? n : plugin.players().get(uuid).lastName();
    }

    public void openStorage(Player p, Room room, int page) {
        boolean owner = room.can(p.getUniqueId(), RoomPerm.STORAGE);
        if (!owner && !p.hasPermission("invasionhousing.bypass")) {
            m().send(p, "storage.not-yours");
            return;
        }
        if (owner && !plugin.settings().storageAnywhere && !room.contains(p.getLocation())
                && !p.hasPermission("invasionhousing.bypass")) {
            m().send(p, "storage.must-be-inside");
            return;
        }
        if (!room.isRented()) {
            m().send(p, "storage.not-rented");
            return;
        }
        if (plugin.storage().isOpenedByOther(room, p)) {
            m().send(p, "storage.in-use");
            return;
        }
        new StorageMenu(plugin, p, room, page).open();
    }

    public void buyUpgrade(Player p, UpgradeType type, Runnable after) {
        UpgradeDef def = plugin.settings().upgrade(type);
        PlayerData d = plugin.players().get(p.getUniqueId());
        int level = plugin.upgrades().level(p.getUniqueId(), type);
        if (level >= def.maxLevel()) {
            m().send(p, "upgrade.max");
            return;
        }
        UpgradeDef.Level next = def.level(level + 1);
        new ConfirmMenu(plugin, p, Items.of(def.icon, def.display, m().rawList("gui.upgrade.confirm-lore"),
                "level", level + 1, "price", plugin.economy().format(next.cost())), () -> {
            if (plugin.upgrades().level(p.getUniqueId(), type) != level) return;
            if (!plugin.economy().withdraw(p, next.cost())) {
                m().send(p, "rent.no-money", "price", plugin.economy().format(next.cost()));
                return;
            }
            plugin.upgrades().set(d, type, level + 1);
            m().send(p, "upgrade.success", "upgrade_mm", def.display, "level", level + 1);
            Room room = plugin.rooms().rentedBy(p.getUniqueId());
            if (room != null && type == UpgradeType.LIGHT) plugin.rooms().rebuild(room);
            if (after != null) after.run();
        }, after).open();
    }

    public void buyFurniture(Player p, FurnitureVariant v, Runnable after) {
        buyFurniture(p, v, after, after);
    }

    /** Confirm menu to buy {@code v}; {@code onBought} runs after a successful purchase. */
    public void buyFurniture(Player p, FurnitureVariant v, Runnable onBought, Runnable onCancel) {
        PlayerData d = plugin.players().get(p.getUniqueId());
        if (plugin.catalog().owns(p, d, v)) return;
        if (!v.buyable || (v.permission != null && !v.permission.isEmpty())) {
            m().send(p, "furniture.not-buyable");
            return;
        }
        new ConfirmMenu(plugin, p, Items.of(v.icon, v.display, m().rawList("gui.furniture.confirm-lore"),
                "price", plugin.economy().format(v.price)), () -> {
            if (d.unlocked().contains(v.id)) return;
            if (!plugin.economy().withdraw(p, v.price)) {
                m().send(p, "rent.no-money", "price", plugin.economy().format(v.price));
                return;
            }
            d.unlocked().add(v.id);
            plugin.players().save(d);
            m().send(p, "furniture.bought", "item_mm", v.display);
            if (onBought != null) onBought.run();
        }, onCancel).open();
    }
}
