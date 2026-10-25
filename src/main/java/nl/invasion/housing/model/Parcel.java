package nl.invasion.housing.model;

import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/** Items left behind in an expired room, waiting at the reception. */
public final class Parcel {

    public long id;
    public final UUID owner;
    public final String roomName;
    public final long created;
    public final long expires;
    public ItemStack[] items;
    public boolean warned;

    public Parcel(long id, UUID owner, String roomName, long created, long expires, ItemStack[] items) {
        this.id = id;
        this.owner = owner;
        this.roomName = roomName;
        this.created = created;
        this.expires = expires;
        this.items = items;
    }

    public int itemCount() {
        int n = 0;
        for (ItemStack i : items) if (i != null && !i.isEmpty()) n += i.getAmount();
        return n;
    }
}
