package nl.invasion.housing.npc;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Fallback when FancyNpcs isn't installed: a frozen, non-persistent villager. */
public final class VanillaNpcBackend implements NpcBackend, Listener {

    private record Spawned(Location location, String name, Consumer<Player> onClick, UUID entity) {}

    private final NamespacedKey tag;
    private final Map<String, Spawned> npcs = new HashMap<>();

    public VanillaNpcBackend(Plugin plugin) {
        this.tag = new NamespacedKey(plugin, "npc");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // remove leftovers from a crash
        for (World w : Bukkit.getWorlds())
            for (Entity e : w.getEntities())
                if (e.getPersistentDataContainer().has(tag)) e.remove();
    }

    @Override
    public boolean ready() {
        return true;
    }

    @Override
    public void spawn(String key, Location location, String displayName, String skin, Consumer<Player> onClick) {
        remove(key);
        UUID id = location.isChunkLoaded() ? create(key, location, displayName).getUniqueId() : null;
        npcs.put(key, new Spawned(location, displayName, onClick, id));
    }

    private Villager create(String key, Location loc, String name) {
        return loc.getWorld().spawn(loc, Villager.class, v -> {
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setCollidable(false);
            v.setPersistent(false);
            v.setRemoveWhenFarAway(false);
            v.setProfession(Villager.Profession.LIBRARIAN);
            if (name != null && !name.isEmpty()) {
                v.customName(MiniMessage.miniMessage().deserialize(name));
                v.setCustomNameVisible(true);
            }
            v.getPersistentDataContainer().set(tag, PersistentDataType.STRING, key);
        });
    }

    @Override
    public void remove(String key) {
        Spawned s = npcs.remove(key);
        if (s != null && s.entity() != null) {
            Entity e = Bukkit.getEntity(s.entity());
            if (e != null) e.remove();
        }
    }

    @Override
    public boolean exists(String key) {
        return npcs.containsKey(key);
    }

    @Override
    public void removeAll() {
        for (String key : npcs.keySet().toArray(String[]::new)) remove(key);
    }

    @Override
    public void tick() {
        for (Map.Entry<String, Spawned> e : npcs.entrySet()) {
            Spawned s = e.getValue();
            Entity ent = s.entity() == null ? null : Bukkit.getEntity(s.entity());
            if ((ent == null || !ent.isValid()) && s.location().isChunkLoaded()) {
                Villager v = create(e.getKey(), s.location(), s.name());
                e.setValue(new Spawned(s.location(), s.name(), s.onClick(), v.getUniqueId()));
            }
        }
    }

    @EventHandler(ignoreCancelled = false)
    public void onInteract(PlayerInteractEntityEvent event) {
        String key = event.getRightClicked().getPersistentDataContainer().get(tag, PersistentDataType.STRING);
        if (key == null) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        Spawned s = npcs.get(key);
        if (s != null) s.onClick().accept(event.getPlayer());
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(tag)) event.setCancelled(true);
    }
}
