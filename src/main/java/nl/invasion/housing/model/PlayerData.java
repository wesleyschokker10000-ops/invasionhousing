package nl.invasion.housing.model;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything that belongs to the player and survives moving to another room. */
public final class PlayerData {

    private final UUID uuid;
    private String lastName = "";
    private final Set<String> unlocked = new HashSet<>();
    private final Map<String, Integer> upgrades = new HashMap<>();
    /** Saved layout: category -> placement (room-local coordinates). */
    private final Map<String, PlacedFurniture> layout = new LinkedHashMap<>();
    private String atmosphere;
    /** MiniMessage strings shown on next join. */
    private final List<String> pendingMessages = new ArrayList<>();

    public PlayerData(UUID uuid) {
        this.uuid = uuid;
    }

    public int upgradeLevel(String key) {
        return upgrades.getOrDefault(key, 0);
    }

    public String toYaml() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("name", lastName);
        y.set("unlocked", new ArrayList<>(unlocked));
        for (var e : upgrades.entrySet()) y.set("upgrades." + e.getKey(), e.getValue());
        y.set("layout", layout.values().stream().map(PlacedFurniture::serialize).toList());
        y.set("atmosphere", atmosphere);
        y.set("pending", pendingMessages);
        return y.saveToString();
    }

    public static PlayerData fromYaml(UUID uuid, String text) throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(text);
        PlayerData d = new PlayerData(uuid);
        d.lastName = y.getString("name", "");
        d.unlocked.addAll(y.getStringList("unlocked"));
        ConfigurationSection up = y.getConfigurationSection("upgrades");
        if (up != null) for (String k : up.getKeys(false)) d.upgrades.put(k, up.getInt(k));
        for (String s : y.getStringList("layout")) {
            PlacedFurniture f = PlacedFurniture.parse(s);
            if (f != null) d.layout.put(f.category(), f);
        }
        d.atmosphere = y.getString("atmosphere");
        d.pendingMessages.addAll(y.getStringList("pending"));
        return d;
    }

    public UUID uuid() { return uuid; }
    public String lastName() { return lastName; }
    public void lastName(String n) { this.lastName = n; }
    public Set<String> unlocked() { return unlocked; }
    public Map<String, Integer> upgrades() { return upgrades; }
    public Map<String, PlacedFurniture> layout() { return layout; }
    public String atmosphere() { return atmosphere; }
    public void atmosphere(String a) { this.atmosphere = a; }
    public List<String> pendingMessages() { return pendingMessages; }
}
