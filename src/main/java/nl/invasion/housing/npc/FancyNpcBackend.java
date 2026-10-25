package nl.invasion.housing.npc;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** NPCs through FancyNpcs (packet based, not saved to FancyNpcs' own files). */
public final class FancyNpcBackend implements NpcBackend {

    private static final UUID CREATOR = new UUID(0L, 0x1A5L);

    private final Plugin plugin;
    private final Map<String, Npc> npcs = new HashMap<>();

    public FancyNpcBackend(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean ready() {
        return FancyNpcsPlugin.get() != null && FancyNpcsPlugin.get().getNpcManager().isLoaded();
    }

    @Override
    public void spawn(String key, Location location, String displayName, String skin, Consumer<Player> onClick) {
        remove(key);
        NpcData data = new NpcData(key, CREATOR, location);
        data.setType(EntityType.PLAYER);
        data.setDisplayName(displayName == null || displayName.isEmpty() ? "<empty>" : displayName);
        if (skin != null && !skin.isBlank()) data.setSkin(skin);
        data.setTurnToPlayer(true);
        data.setShowInTab(false);
        data.setCollidable(false);
        // FancyNpcs may call this off the main thread; always hop back.
        data.setOnClick(player -> Bukkit.getScheduler().runTask(plugin, () -> onClick.accept(player)));

        Npc npc = FancyNpcsPlugin.get().getNpcAdapter().apply(data);
        npc.setSaveToFile(false);
        FancyNpcsPlugin.get().getNpcManager().registerNpc(npc);
        npc.create();
        npc.spawnForAll();
        npcs.put(key, npc);
    }

    @Override
    public void remove(String key) {
        Npc npc = npcs.remove(key);
        if (npc == null) npc = FancyNpcsPlugin.get().getNpcManager().getNpc(key, CREATOR);
        if (npc == null) return;
        npc.removeForAll();
        FancyNpcsPlugin.get().getNpcManager().removeNpc(npc);
    }

    @Override
    public boolean exists(String key) {
        return npcs.containsKey(key);
    }

    @Override
    public void removeAll() {
        for (String key : npcs.keySet().toArray(String[]::new)) remove(key);
    }
}
