package nl.invasion.housing.gui;

import net.kyori.adventure.text.Component;
import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.RoomPerm;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/**
 * A menu about a room the viewer has access to. Closes itself when the viewer lost the needed
 * permission while it was open (rental ended, member removed, permission taken away).
 */
public abstract class RoomMenu extends Menu {

    protected final Room room;

    protected RoomMenu(InvasionHousing plugin, Player player, int rows, Component title, Room room) {
        super(plugin, player, rows, title);
        this.room = room;
    }

    /** Permission needed to use this menu; null = renter or any member. */
    protected RoomPerm required() {
        return null;
    }

    /** True for menus only the renter may use (upgrades, atmosphere). */
    protected boolean ownerOnly() {
        return false;
    }

    protected boolean isOwner() {
        return player.getUniqueId().equals(room.renter());
    }

    protected boolean can(RoomPerm perm) {
        return room.can(player.getUniqueId(), perm);
    }

    private boolean allowed() {
        if (!room.isRented()) return false;
        if (ownerOnly()) return isOwner();
        RoomPerm perm = required();
        return perm == null ? room.hasAccess(player.getUniqueId()) : can(perm);
    }

    @Override
    public void open() {
        if (!allowed()) {
            plugin.messages().send(player, "members.no-permission");
            return;
        }
        super.open();
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        if (!allowed()) {
            event.setCancelled(true);
            player.closeInventory();
            plugin.messages().send(player, "members.no-permission");
            return;
        }
        super.handleClick(event);
    }
}
