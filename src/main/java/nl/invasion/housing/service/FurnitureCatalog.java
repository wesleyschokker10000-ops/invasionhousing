package nl.invasion.housing.service;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.Category;
import nl.invasion.housing.model.FurnitureVariant;
import nl.invasion.housing.model.PlayerData;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Categories and furniture variants from furniture.yml. */
public final class FurnitureCatalog {

    private final InvasionHousing plugin;
    private final File file;
    private final Map<String, Category> categories = new LinkedHashMap<>();
    private final Map<String, FurnitureVariant> variants = new LinkedHashMap<>();

    public FurnitureCatalog(InvasionHousing plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "furniture.yml");
    }

    public void load() {
        if (!file.exists()) plugin.saveResource("furniture.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        categories.clear();
        variants.clear();
        ConfigurationSection cats = y.getConfigurationSection("categories");
        if (cats != null) {
            for (String id : cats.getKeys(false)) {
                Material icon = Material.matchMaterial(cats.getString(id + ".icon", "PAPER"));
                categories.put(id.toLowerCase(Locale.ROOT), new Category(id.toLowerCase(Locale.ROOT),
                        cats.getString(id + ".display", id), icon == null ? Material.PAPER : icon));
            }
        }
        ConfigurationSection furn = y.getConfigurationSection("furniture");
        if (furn != null) {
            for (String id : furn.getKeys(false)) {
                ConfigurationSection s = furn.getConfigurationSection(id);
                if (s == null) continue;
                FurnitureVariant v = new FurnitureVariant(id.toLowerCase(Locale.ROOT));
                v.category = s.getString("category", "meubel").toLowerCase(Locale.ROOT);
                v.display = s.getString("display", id);
                v.schematic = s.getString("schematic", id + ".schem");
                v.price = s.getDouble("price", 0);
                v.tier = s.getInt("tier", 1);
                Material icon = Material.matchMaterial(s.getString("icon", "PAPER"));
                v.icon = icon == null ? Material.PAPER : icon;
                v.permission = s.getString("permission", "");
                v.buyable = s.getBoolean("buyable", true);
                v.lore = new ArrayList<>(s.getStringList("lore"));
                if (!categories.containsKey(v.category)) {
                    plugin.getLogger().warning("Meubel " + id + " heeft onbekende categorie " + v.category);
                }
                variants.put(v.id, v);
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("Meubel-catalogus van InvasionHousing. Beheer met /ih category en /ih furniture."));
        for (Category c : categories.values()) {
            y.set("categories." + c.id() + ".display", c.display());
            y.set("categories." + c.id() + ".icon", c.icon().name());
        }
        y.createSection("furniture");
        for (FurnitureVariant v : variants.values()) {
            String p = "furniture." + v.id + ".";
            y.set(p + "category", v.category);
            y.set(p + "display", v.display);
            y.set(p + "schematic", v.schematic);
            y.set(p + "price", v.price);
            y.set(p + "tier", v.tier);
            y.set(p + "icon", v.icon.name());
            y.set(p + "permission", v.permission == null ? "" : v.permission);
            y.set(p + "buyable", v.buyable);
            y.set(p + "lore", v.lore);
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Kon furniture.yml niet opslaan: " + e.getMessage());
        }
    }

    public Map<String, Category> categories() {
        return categories;
    }

    public Category category(String id) {
        return id == null ? null : categories.get(id.toLowerCase(Locale.ROOT));
    }

    public FurnitureVariant variant(String id) {
        return id == null ? null : variants.get(id.toLowerCase(Locale.ROOT));
    }

    public Map<String, FurnitureVariant> variants() {
        return variants;
    }

    public List<FurnitureVariant> inCategory(String category) {
        List<FurnitureVariant> out = new ArrayList<>();
        for (FurnitureVariant v : variants.values()) if (v.category.equalsIgnoreCase(category)) out.add(v);
        out.sort(Comparator.comparingInt((FurnitureVariant v) -> v.tier).thenComparingDouble(v -> v.price));
        return out;
    }

    /** Owned = free, unlocked (bought/given) or granted through its permission. */
    public boolean owns(Player p, PlayerData data, FurnitureVariant v) {
        if (data.unlocked().contains(v.id)) return true;
        if (v.permission != null && !v.permission.isEmpty()) return p != null && p.hasPermission(v.permission);
        return v.price <= 0 && v.buyable;
    }

    /** Does the renter of {@code room} own {@code v}? Members furnish with the renter's furniture. */
    public boolean ownsForRoom(nl.invasion.housing.model.Room room, FurnitureVariant v) {
        if (room.renter() == null) return false;
        PlayerData data = plugin.players().get(room.renter());
        Player renter = org.bukkit.Bukkit.getPlayer(room.renter());
        return renter != null ? owns(renter, data, v) : ownsOffline(data, v);
    }

    public boolean ownsOffline(PlayerData data, FurnitureVariant v) {
        return data.unlocked().contains(v.id) || v.isFree();
    }
}
