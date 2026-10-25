package nl.invasion.housing.npc;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.function.Consumer;

public interface NpcBackend {

    /** False while the backend can't spawn yet (e.g. FancyNpcs still loading). */
    boolean ready();

    void spawn(String key, Location location, String displayName, String skin, Consumer<Player> onClick);

    void remove(String key);

    boolean exists(String key);

    void removeAll();

    /** Called every few seconds to repair NPCs (e.g. after chunk unloads). */
    default void tick() { }
}
