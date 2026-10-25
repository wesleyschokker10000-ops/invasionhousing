package nl.invasion.housing.listener;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Room;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;

import java.util.List;

/**
 * Rooms are only changed through furniture schematics, so nobody builds or griefs inside them
 * (players with invasionhousing.bypass excepted).
 */
public final class ProtectionListener implements Listener {

    private final InvasionHousing plugin;

    public ProtectionListener(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    private Room room(Block b) {
        return plugin.rooms().atBlock(b);
    }

    private boolean mayBuild(Player p, Room room) {
        if (p.hasPermission("invasionhousing.bypass")) return true;
        return plugin.settings().renterCanBuild && p.getUniqueId().equals(room.renter());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Room r = room(e.getBlock());
        if (r != null && !mayBuild(e.getPlayer(), r)) {
            e.setCancelled(true);
            plugin.messages().actionBar(e.getPlayer(), "protect.no-build");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Room r = room(e.getBlock());
        if (r != null && !mayBuild(e.getPlayer(), r)) {
            e.setCancelled(true);
            plugin.messages().actionBar(e.getPlayer(), "protect.no-build");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        Room r = room(e.getBlock());
        if (r != null && !mayBuild(e.getPlayer(), r)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketFillEvent e) {
        Room r = room(e.getBlock());
        if (r != null && !mayBuild(e.getPlayer(), r)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        strip(e.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent e) {
        strip(e.blockList());
    }

    private void strip(List<Block> blocks) {
        blocks.removeIf(b -> room(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        Room to = room(e.getToBlock());
        if (to != null && to != room(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) {
            if (room(b) != null || room(b.getRelative(e.getDirection())) != null) {
                e.setCancelled(true);
                return;
            }
        }
        if (room(e.getBlock().getRelative(e.getDirection())) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) {
            if (room(b) != null) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (room(e.getBlock()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        Room r = room(e.getBlock());
        if (r == null) return;
        if (e.getPlayer() != null && mayBuild(e.getPlayer(), r)) return;
        e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent e) {
        if (e.getEntity() instanceof Player p && mayBuildAt(p, e.getBlock())) return;
        if (room(e.getBlock()) != null) e.setCancelled(true);
    }

    private boolean mayBuildAt(Player p, Block b) {
        Room r = room(b);
        return r == null || mayBuild(p, r);
    }

    // ------------------------------------------------------------------ decoration entities

    private Room roomOf(Entity e) {
        return plugin.rooms().at(e.getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent e) {
        Room r = roomOf(e.getEntity());
        if (r == null) return;
        if (e instanceof HangingBreakByEntityEvent be && be.getRemover() instanceof Player p
                && p.hasPermission("invasionhousing.bypass")) return;
        e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        Entity ent = e.getRightClicked();
        if (!(ent instanceof Hanging) && !(ent instanceof ArmorStand)) return;
        Room r = roomOf(ent);
        if (r != null && !e.getPlayer().hasPermission("invasionhousing.bypass")) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        Room r = roomOf(e.getRightClicked());
        if (r != null && !e.getPlayer().hasPermission("invasionhousing.bypass")) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Entity ent = e.getEntity();
        if (!(ent instanceof Hanging) && !(ent instanceof ArmorStand)) return;
        Room r = roomOf(ent);
        if (r == null) return;
        Entity damager = e.getDamager();
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Entity shooter) damager = shooter;
        if (damager instanceof Player p && p.hasPermission("invasionhousing.bypass")) return;
        e.setCancelled(true);
    }
}
