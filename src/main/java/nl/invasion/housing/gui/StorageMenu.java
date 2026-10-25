package nl.invasion.housing.gui;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.util.Items;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.Arrays;
import java.util.List;

/**
 * The room safe. Each page has {@code rows} storage rows plus one navigation row at the bottom.
 * Contents are written back to the room when the page is closed or switched.
 */
public final class StorageMenu extends Menu {

    private final Room room;
    private final int page;
    private final int pages;
    private final int storageSlots;
    private boolean switching;

    public StorageMenu(InvasionHousing plugin, Player player, Room room, int page) {
        this(plugin, player, room, page, plugin.zones().storageRows(room), plugin.zones().storagePages(room));
    }

    private StorageMenu(InvasionHousing plugin, Player player, Room room, int page, int rows, int pages) {
        super(plugin, player, rows + 1, plugin.messages().get("gui.storage.title",
                "page", Math.min(page, pages - 1) + 1, "pages", pages));
        this.room = room;
        this.pages = pages;
        this.page = Math.max(0, Math.min(page, pages - 1));
        this.storageSlots = rows * 9;
    }

    @Override
    protected void build() {
        ItemStack[] content = pageContent();
        for (int i = 0; i < storageSlots && i < content.length; i++) getInventory().setItem(i, content[i]);
        int base = storageSlots;
        var m = plugin.messages();
        for (int i = base; i < base + 9; i++) set(i, Items.filler());
        if (page > 0) set(base + 3, Items.of(Material.ARROW, m.raw("gui.storage.prev"), List.of()), e -> switchTo(page - 1));
        set(base + 4, Items.of(Material.BOOK, m.raw("gui.storage.info"), m.rawList("gui.storage.info-lore"),
                "page", page + 1, "pages", pages));
        if (page < pages - 1) set(base + 5, Items.of(Material.ARROW, m.raw("gui.storage.next"), List.of()), e -> switchTo(page + 1));
        plugin.storage().register(room, this);
    }

    private ItemStack[] pageContent() {
        List<ItemStack[]> s = room.storage();
        while (s.size() <= page) s.add(new ItemStack[storageSlots]);
        ItemStack[] content = s.get(page);
        if (content.length < storageSlots) {
            content = Arrays.copyOf(content, storageSlots);
            s.set(page, content);
        }
        return content;
    }

    private void switchTo(int newPage) {
        save();
        switching = true;
        new StorageMenu(plugin, player, room, newPage).open();
    }

    /** Copies the inventory back into the room (keeps overflow slots from a bigger past layout). */
    public void save() {
        ItemStack[] content = pageContent();
        for (int i = 0; i < storageSlots; i++) {
            ItemStack it = getInventory().getItem(i);
            content[i] = it == null || it.isEmpty() ? null : it;
        }
        plugin.rooms().saveStorage(room);
    }

    public Room room() {
        return room;
    }

    public Player viewer() {
        return player;
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        Inventory top = getInventory();
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            event.setCancelled(true);
            return;
        }
        if (event.getClickedInventory() == top) {
            if (event.getSlot() >= storageSlots) super.handleClick(event);
            return; // normal storage slot: vanilla behaviour
        }
        if (event.isShiftClick() && event.getCurrentItem() != null) {
            // move into storage slots only, never into the nav row
            event.setCancelled(true);
            ItemStack moving = event.getCurrentItem();
            for (int i = 0; i < storageSlots && moving.getAmount() > 0; i++) {
                ItemStack slot = top.getItem(i);
                if (slot != null && slot.isSimilar(moving) && slot.getAmount() < slot.getMaxStackSize()) {
                    int add = Math.min(moving.getAmount(), slot.getMaxStackSize() - slot.getAmount());
                    slot.setAmount(slot.getAmount() + add);
                    moving.setAmount(moving.getAmount() - add);
                }
            }
            for (int i = 0; i < storageSlots && moving.getAmount() > 0; i++) {
                if (top.getItem(i) == null || top.getItem(i).isEmpty()) {
                    top.setItem(i, moving.clone());
                    moving.setAmount(0);
                }
            }
            event.setCurrentItem(moving.getAmount() > 0 ? moving : null);
        }
    }

    @Override
    public void handleDrag(InventoryDragEvent event) {
        for (int slot : event.getRawSlots()) {
            if (slot >= storageSlots && slot < getInventory().getSize()) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @Override
    public void handleClose(InventoryCloseEvent event) {
        if (!switching) save();
        plugin.storage().unregister(room, this);
        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_CLOSE, 0.5f, 1f);
    }

    /** Used before a rental ends so nothing can be duplicated. */
    public void forceClose() {
        save();
        switching = true;
        plugin.storage().unregister(room, this);
        player.closeInventory();
    }
}
