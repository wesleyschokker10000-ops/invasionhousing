package nl.invasion.housing.service;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.model.FurnitureVariant;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.Zone;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Zones from zones.yml and every value that depends on them. All room-related numbers (price,
 * slots, safe size, door, members, light, NPC) should be read through here, so the zone bonus or
 * penalty is always applied on top of the renter's upgrades.
 */
public final class ZoneService {

    private final InvasionHousing plugin;
    private final File file;
    private final Map<String, Zone> zones = new LinkedHashMap<>();
    private String defaultZone = "standaard";

    public ZoneService(InvasionHousing plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "zones.yml");
    }

    public void load() {
        if (!file.exists()) plugin.saveResource("zones.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        zones.clear();
        ConfigurationSection s = y.getConfigurationSection("zones");
        if (s != null) {
            for (String id : s.getKeys(false)) {
                ConfigurationSection zs = s.getConfigurationSection(id);
                if (zs != null) zones.put(id.toLowerCase(Locale.ROOT), Zone.load(id, zs));
            }
        }
        if (zones.isEmpty()) zones.put("standaard", new Zone("standaard"));
        defaultZone = y.getString("default-zone", zones.keySet().iterator().next()).toLowerCase(Locale.ROOT);
        if (!zones.containsKey(defaultZone)) {
            plugin.getLogger().warning("default-zone '" + defaultZone + "' bestaat niet in zones.yml");
            defaultZone = zones.keySet().iterator().next();
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("Zones van InvasionHousing. Beheer in-game met /ih zone. Uitleg per eigenschap: /ih zone help"));
        y.set("default-zone", defaultZone);
        for (Zone z : zones.values()) y.createSection("zones." + z.id, z.toMap());
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Kon zones.yml niet opslaan: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ lookup

    public Map<String, Zone> all() {
        return zones;
    }

    public Zone get(String id) {
        return id == null ? null : zones.get(id.toLowerCase(Locale.ROOT));
    }

    public String defaultZone() {
        return defaultZone;
    }

    public void defaultZone(String id) {
        defaultZone = id.toLowerCase(Locale.ROOT);
    }

    /** The room's zone, or the default zone when it has none / an unknown one. */
    public Zone of(Room room) {
        Zone z = get(room.zone());
        return z != null ? z : zones.get(defaultZone);
    }

    public boolean mayRent(Player p, Zone zone) {
        return zone.permission == null || zone.permission.isEmpty() || p.hasPermission(zone.permission)
                || p.hasPermission("invasionhousing.bypass");
    }

    public List<Room> rooms(Zone zone) {
        List<Room> out = new ArrayList<>();
        for (Room r : plugin.rooms().all()) if (of(r) == zone) out.add(r);
        return out;
    }

    // ------------------------------------------------------------------ effective values

    public double price(Room room) {
        return Math.round(room.price() * of(room).priceMultiplier * 100) / 100.0;
    }

    public int refundPercent(Room room) {
        return of(room).refundPercent;
    }

    public int slots(Room room) {
        return Math.max(0, plugin.upgrades().slots(room.renter()) + of(room).bonusSlots);
    }

    public int storageRows(Room room) {
        return Math.max(1, Math.min(5, plugin.upgrades().storageRows(room.renter()) + of(room).bonusStorageRows));
    }

    public int storagePages(Room room) {
        return Math.max(1, plugin.upgrades().storagePages(room.renter()) + of(room).bonusStoragePages);
    }

    public int maxMembers(Room room) {
        int z = of(room).maxMembers;
        return z >= 0 ? z : plugin.settings().maxMembers;
    }

    public int doorOpenSeconds(Room room) {
        return Math.max(1, plugin.upgrades().doorOpenSeconds(room.renter()) + of(room).doorExtraSeconds);
    }

    public boolean doorAntiBreak(Room room) {
        Boolean forced = of(room).doorAntiBreak;
        return forced != null ? forced : plugin.upgrades().doorAntiBreak(room.renter());
    }

    public int lightLevel(Room room) {
        return Math.max(of(room).lightLevel, plugin.upgrades().lightLevel(room.renter()));
    }

    public boolean roomNpc(Room room) {
        return plugin.settings().roomNpcEnabled && of(room).roomNpc;
    }

    /** null when allowed, otherwise a messages.yml key explaining why not. */
    public String blockReason(Room room, FurnitureVariant v) {
        Zone z = of(room);
        if (!z.allowsCategory(v.category)) return "zone.furniture-category";
        if (!z.allowsTier(v.tier)) return "zone.furniture-tier";
        return null;
    }

    // ------------------------------------------------------------------ description

    /** Generated pros (green) and cons (red) of a zone, as MiniMessage lines. */
    public List<String> describe(Zone z) {
        var m = plugin.messages();
        List<String> out = new ArrayList<>(z.lore);
        if (z.priceMultiplier != 1.0) out.add(line(z.priceMultiplier < 1, m.raw("zone.desc.price")
                .replace("<value>", pct(z.priceMultiplier))));
        if (z.minFloorArea > 0) out.add(line(true, m.raw("zone.desc.min-area").replace("<value>", String.valueOf(z.minFloorArea))));
        if (z.maxFloorArea > 0) out.add(line(false, m.raw("zone.desc.max-area").replace("<value>", String.valueOf(z.maxFloorArea))));
        if (z.bonusSlots != 0) out.add(line(z.bonusSlots > 0, m.raw("zone.desc.slots").replace("<value>", signed(z.bonusSlots))));
        if (z.bonusStorageRows != 0) out.add(line(z.bonusStorageRows > 0, m.raw("zone.desc.rows").replace("<value>", signed(z.bonusStorageRows))));
        if (z.bonusStoragePages != 0) out.add(line(z.bonusStoragePages > 0, m.raw("zone.desc.pages").replace("<value>", signed(z.bonusStoragePages))));
        if (z.maxMembers >= 0) out.add(line(z.maxMembers >= plugin.settings().maxMembers,
                m.raw("zone.desc.members").replace("<value>", String.valueOf(z.maxMembers))));
        if (z.maxFurnitureTier > 0) out.add(line(false, m.raw("zone.desc.tier").replace("<value>", String.valueOf(z.maxFurnitureTier))));
        if (!z.categories.isEmpty()) out.add(line(false, m.raw("zone.desc.categories").replace("<value>", String.join(", ", z.categories))));
        if (z.doorAntiBreak != null) out.add(line(z.doorAntiBreak, m.raw(z.doorAntiBreak ? "zone.desc.door-safe" : "zone.desc.door-unsafe")));
        if (z.doorExtraSeconds != 0) out.add(line(z.doorExtraSeconds > 0, m.raw("zone.desc.door-seconds").replace("<value>", signed(z.doorExtraSeconds))));
        if (!z.roomNpc) out.add(line(false, m.raw("zone.desc.no-npc")));
        if (z.refundPercent < 100) out.add(line(false, m.raw("zone.desc.refund").replace("<value>", String.valueOf(z.refundPercent))));
        if (z.lightLevel > 0) out.add(line(true, m.raw("zone.desc.light")));
        return out;
    }

    private String line(boolean good, String text) {
        return plugin.messages().raw(good ? "zone.desc.pro" : "zone.desc.con").replace("<text>", text);
    }

    private static String signed(int v) {
        return (v > 0 ? "+" : "") + v;
    }

    private static String pct(double mult) {
        return "×" + (mult == Math.floor(mult) ? String.valueOf((int) mult) : String.valueOf(mult).replace(".", ","));
    }
}
