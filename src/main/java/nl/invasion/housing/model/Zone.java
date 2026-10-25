package nl.invasion.housing.model;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A group of rooms with its own rules: who may rent there, how much it costs, how big rooms must
 * be, and bonuses/penalties on top of the renter's upgrades.
 */
public final class Zone {

    public final String id;
    public String display;
    public Material icon = Material.OAK_DOOR;
    /** Extra description lines (MiniMessage) shown above the generated pros/cons. */
    public List<String> lore = new ArrayList<>();
    /** Needed to rent here; empty = everyone. */
    public String permission = "";
    public double priceMultiplier = 1.0;
    /** Floor area (width x depth of the room bounds) rooms in this zone must have; 0 = no limit. */
    public int minFloorArea;
    public int maxFloorArea;
    public int bonusSlots;
    public int bonusStorageRows;
    public int bonusStoragePages;
    /** -1 = use members.max from config.yml. */
    public int maxMembers = -1;
    /** Highest furniture tier allowed; 0 = no limit. */
    public int maxFurnitureTier;
    /** Allowed furniture categories; empty = all. */
    public List<String> categories = new ArrayList<>();
    /** true/false forces the door to be (un)breakable for mobs; null = the renter's door upgrade decides. */
    public Boolean doorAntiBreak;
    public int doorExtraSeconds;
    public boolean roomNpc = true;
    /** Percentage of the remaining rent paid back when leaving. */
    public int refundPercent = 100;
    /** Minimum light level in rooms here (on top of the light upgrade). */
    public int lightLevel;

    public Zone(String id) {
        this.id = id.toLowerCase(Locale.ROOT);
        this.display = id;
    }

    public boolean allowsCategory(String category) {
        return categories.isEmpty() || categories.stream().anyMatch(c -> c.equalsIgnoreCase(category));
    }

    public boolean allowsTier(int tier) {
        return maxFurnitureTier <= 0 || tier <= maxFurnitureTier;
    }

    public boolean fitsArea(int area) {
        return (minFloorArea <= 0 || area >= minFloorArea) && (maxFloorArea <= 0 || area <= maxFloorArea);
    }

    public static int floorArea(Box b) {
        return (b.maxX() - b.minX() + 1) * (b.maxZ() - b.minZ() + 1);
    }

    // ------------------------------------------------------------------ (de)serialization

    public static Zone load(String id, ConfigurationSection s) {
        Zone z = new Zone(id);
        z.display = s.getString("display", id);
        Material icon = Material.matchMaterial(s.getString("icon", "OAK_DOOR"));
        if (icon != null) z.icon = icon;
        z.lore = new ArrayList<>(s.getStringList("lore"));
        z.permission = s.getString("permission", "");
        z.priceMultiplier = s.getDouble("price-multiplier", 1.0);
        z.minFloorArea = s.getInt("min-floor-area", 0);
        z.maxFloorArea = s.getInt("max-floor-area", 0);
        z.bonusSlots = s.getInt("bonus-slots", 0);
        z.bonusStorageRows = s.getInt("bonus-storage-rows", 0);
        z.bonusStoragePages = s.getInt("bonus-storage-pages", 0);
        z.maxMembers = s.getInt("max-members", -1);
        z.maxFurnitureTier = s.getInt("max-furniture-tier", 0);
        z.categories = new ArrayList<>(s.getStringList("categories"));
        z.doorAntiBreak = s.isBoolean("door-anti-break") ? s.getBoolean("door-anti-break") : null;
        z.doorExtraSeconds = s.getInt("door-extra-seconds", 0);
        z.roomNpc = s.getBoolean("room-npc", true);
        z.refundPercent = Math.max(0, Math.min(100, s.getInt("refund-percent", 100)));
        z.lightLevel = Math.max(0, Math.min(15, s.getInt("light-level", 0)));
        return z;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("display", display);
        m.put("icon", icon.name());
        m.put("lore", lore);
        m.put("permission", permission);
        m.put("price-multiplier", priceMultiplier);
        m.put("min-floor-area", minFloorArea);
        m.put("max-floor-area", maxFloorArea);
        m.put("bonus-slots", bonusSlots);
        m.put("bonus-storage-rows", bonusStorageRows);
        m.put("bonus-storage-pages", bonusStoragePages);
        m.put("max-members", maxMembers);
        m.put("max-furniture-tier", maxFurnitureTier);
        m.put("categories", categories);
        m.put("door-anti-break", doorAntiBreak == null ? "upgrade" : doorAntiBreak);
        m.put("door-extra-seconds", doorExtraSeconds);
        m.put("room-npc", roomNpc);
        m.put("refund-percent", refundPercent);
        m.put("light-level", lightLevel);
        return m;
    }

    /** Sets one property from a command string. Returns an error message or null. */
    public String set(String key, String value) {
        try {
            switch (key.toLowerCase(Locale.ROOT)) {
                case "display" -> display = value;
                case "icon" -> {
                    Material m = Material.matchMaterial(value);
                    if (m == null || !m.isItem()) return "onbekend item";
                    icon = m;
                }
                case "lore" -> lore = value.equalsIgnoreCase("none") ? new ArrayList<>() : new ArrayList<>(List.of(value.split("\\|")));
                case "permission" -> permission = value.equalsIgnoreCase("none") ? "" : value;
                case "price-multiplier" -> priceMultiplier = Math.max(0, Double.parseDouble(value.replace(",", ".")));
                case "min-floor-area" -> minFloorArea = Integer.parseInt(value);
                case "max-floor-area" -> maxFloorArea = Integer.parseInt(value);
                case "bonus-slots" -> bonusSlots = Integer.parseInt(value);
                case "bonus-storage-rows" -> bonusStorageRows = Integer.parseInt(value);
                case "bonus-storage-pages" -> bonusStoragePages = Integer.parseInt(value);
                case "max-members" -> maxMembers = Integer.parseInt(value);
                case "max-furniture-tier" -> maxFurnitureTier = Integer.parseInt(value);
                case "categories" -> categories = value.equalsIgnoreCase("all") || value.equalsIgnoreCase("none")
                        ? new ArrayList<>() : new ArrayList<>(List.of(value.toLowerCase(Locale.ROOT).split("\\s*,\\s*")));
                case "door-anti-break" -> doorAntiBreak = value.equalsIgnoreCase("upgrade") ? null : Boolean.parseBoolean(value);
                case "door-extra-seconds" -> doorExtraSeconds = Integer.parseInt(value);
                case "room-npc" -> roomNpc = Boolean.parseBoolean(value);
                case "refund-percent" -> refundPercent = Math.max(0, Math.min(100, Integer.parseInt(value)));
                case "light-level" -> lightLevel = Math.max(0, Math.min(15, Integer.parseInt(value)));
                default -> {
                    return "onbekende eigenschap";
                }
            }
        } catch (NumberFormatException e) {
            return "moet een getal zijn";
        }
        return null;
    }

    public static final List<String> PROPERTIES = List.of("display", "icon", "lore", "permission", "price-multiplier",
            "min-floor-area", "max-floor-area", "bonus-slots", "bonus-storage-rows", "bonus-storage-pages", "max-members",
            "max-furniture-tier", "categories", "door-anti-break", "door-extra-seconds", "room-npc", "refund-percent", "light-level");
}
