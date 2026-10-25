package nl.invasion.housing.listener;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.BlockPos;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.RoomPerm;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.type.Door;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.entity.EntityBreakDoorEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;

/** Doors (renter only, auto-close, rent menu for free rooms) and the room safe block. */
public final class RoomInteractListener implements Listener {

    private final InvasionHousing plugin;
    private final Map<String, BukkitTask> closeTasks = new HashMap<>();

    public RoomInteractListener(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        if (plugin.placement().inSession(event.getPlayer().getUniqueId())) return;
        Block block = event.getClickedBlock();
        Player p = event.getPlayer();

        Room room = plugin.rooms().withDoor(block);
        if (room != null) {
            event.setCancelled(true);
            if (event.getHand() != EquipmentSlot.HAND) return;
            handleDoor(p, room, block);
            return;
        }

        room = plugin.rooms().withStorage(block);
        if (room != null) {
            event.setCancelled(true);
            if (event.getHand() != EquipmentSlot.HAND) return;
            plugin.actions().openStorage(p, room, 0);
            return;
        }

        room = plugin.rooms().atBlock(block);
        if (room == null || p.hasPermission("invasionhousing.bypass")) return;
        if (!room.can(p.getUniqueId(), RoomPerm.INTERACT)) {
            event.setCancelled(true);
            return;
        }
        if (block.getState(false) instanceof Container) {
            // furniture containers are decorative: their content would be wiped on every rebuild
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND) plugin.messages().send(p, "storage.decorative");
        }
    }

    private void handleDoor(Player p, Room room, Block clicked) {
        boolean renter = room.can(p.getUniqueId(), RoomPerm.DOOR);
        boolean bypass = p.hasPermission("invasionhousing.bypass");
        if (!room.isRented() && !(bypass && p.isSneaking())) {
            plugin.actions().confirmRent(p, room);
            return;
        }
        if (!renter && !bypass) {
            plugin.messages().send(p, "door.occupied");
            p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 0.5f, 1.5f);
            return;
        }
        BlockPos base = room.doorAt(BlockPos.of(clicked));
        if (base == null) return;
        Block lower = base.block(clicked.getWorld());
        boolean open = lower.getBlockData() instanceof Openable o && o.isOpen();
        setOpen(lower, !open);
        String key = room.id() + "@" + base;
        BukkitTask old = closeTasks.remove(key);
        if (old != null) old.cancel();
        if (!open) {
            int seconds = plugin.zones().doorOpenSeconds(room);
            closeTasks.put(key, Bukkit.getScheduler().runTaskLater(plugin, () -> {
                closeTasks.remove(key);
                setOpen(lower, false);
            }, seconds * 20L));
        }
    }

    public static void setOpen(Block lower, boolean open) {
        if (!(lower.getBlockData() instanceof Openable o) || o.isOpen() == open) return;
        o.setOpen(open);
        lower.setBlockData(o, false);
        if (o instanceof Door) {
            Block upper = lower.getRelative(BlockFace.UP);
            if (upper.getBlockData() instanceof Door ud) {
                ud.setOpen(open);
                upper.setBlockData(ud, false);
            }
        }
        boolean iron = lower.getType().name().contains("IRON");
        Sound s = open ? (iron ? Sound.BLOCK_IRON_DOOR_OPEN : Sound.BLOCK_WOODEN_DOOR_OPEN)
                : (iron ? Sound.BLOCK_IRON_DOOR_CLOSE : Sound.BLOCK_WOODEN_DOOR_CLOSE);
        lower.getWorld().playSound(lower.getLocation().add(0.5, 0.5, 0.5), s, 1f, 1f);
    }

    /** Buttons / plates outside the room must not open its door. */
    @EventHandler
    public void onRedstone(BlockRedstoneEvent event) {
        if (plugin.rooms().withDoor(event.getBlock()) != null) event.setNewCurrent(event.getOldCurrent());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreakDoor(EntityBreakDoorEvent event) {
        Room room = plugin.rooms().withDoor(event.getBlock());
        if (room == null) return;
        if (room.isRented() ? plugin.zones().doorAntiBreak(room) : Boolean.TRUE.equals(plugin.zones().of(room).doorAntiBreak)) {
            event.setCancelled(true);
            return;
        }
        BlockPos base = room.doorAt(BlockPos.of(event.getBlock()));
        Block lower = base.block(event.getBlock().getWorld());
        Block upper = lower.getRelative(BlockFace.UP);
        BlockData lowerData = lower.getBlockData().clone();
        BlockData upperData = upper.getBlockData().clone();
        if (lowerData instanceof Openable o) o.setOpen(false);
        if (upperData instanceof Openable o) o.setOpen(false);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (lower.getType().isAir()) lower.setBlockData(lowerData, false);
            if (upperData instanceof Door && upper.getType().isAir()) upper.setBlockData(upperData, false);
        }, plugin.settings().doorRestoreSeconds * 20L);
    }
}
