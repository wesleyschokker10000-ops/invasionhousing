package nl.invasion.housing.config;

import nl.invasion.housing.model.RoomPerm;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/** Strongly typed view of config.yml. Rebuilt on every reload. */
public final class Settings {

    public final String databaseFile;

    public final int periodDays;
    public final int maxPrepaidPeriods;
    public final int warningDays;
    /** Warning thresholds before expiry in millis, largest first. */
    public final List<Long> warnings = new ArrayList<>();
    public final boolean refundOnLeave;
    public final int checkIntervalSeconds;
    public final boolean allowCommandRent;

    public final int receptionHoldDays;
    public final boolean receptionCommandAccess;

    public final boolean teleportAfterRent;

    public final int defaultDoorOpenSeconds;
    public final int doorRestoreSeconds;

    public final int nameMaxLength;
    public final boolean storageAnywhere;
    public final boolean renterCanBuild;

    public final int maxMembers;
    /** Member role presets from config (members.roles), in config order. */
    public final Map<String, Role> roles = new LinkedHashMap<>();
    public final String defaultRole;

    public final boolean roomNpcEnabled;
    public final String roomNpcName;
    public final String roomNpcSkin;
    public final int roomNpcDespawnSeconds;
    public final String receptionName;
    public final String receptionSkin;

    public final int placementMaxDistance;
    public final int baseSlots;

    public final boolean upgradesFollowPlayer;
    public final Map<String, UpgradeDef> upgrades = new LinkedHashMap<>();
    public final List<AtmosphereEffect> atmosphereEffects = new ArrayList<>();

    public final boolean worldGuardEnabled;
    public final int worldGuardPriority;
    public final Map<String, String> worldGuardFlags = new LinkedHashMap<>();

    public Settings(FileConfiguration c, Logger log) {
        databaseFile = c.getString("storage.file", "data.db");

        periodDays = Math.max(1, c.getInt("rent.period-days", 7));
        maxPrepaidPeriods = Math.max(1, c.getInt("rent.max-prepaid-periods", 4));
        warningDays = Math.max(0, c.getInt("rent.warning-days", 2));
        for (String w : c.getStringList("rent.warnings")) {
            long ms = parseDuration(w);
            if (ms > 0) warnings.add(ms);
            else log.warning("Ongeldige waarschuwing in rent.warnings: " + w + " (gebruik bv. 2d, 12h, 30m)");
        }
        if (warnings.isEmpty() && warningDays > 0) warnings.add(warningDays * 86_400_000L);
        warnings.sort(java.util.Comparator.reverseOrder());
        refundOnLeave = c.getBoolean("rent.refund-on-leave", true);
        checkIntervalSeconds = Math.max(5, c.getInt("rent.check-interval-seconds", 60));
        allowCommandRent = c.getBoolean("rent.allow-command-rent", false);

        receptionHoldDays = Math.max(1, c.getInt("reception.hold-days", 7));
        receptionCommandAccess = c.getBoolean("reception.command-access", false);

        teleportAfterRent = c.getBoolean("teleport.after-rent", false);

        defaultDoorOpenSeconds = Math.max(1, c.getInt("door.default-open-seconds", 3));
        doorRestoreSeconds = Math.max(1, c.getInt("door.restore-broken-after-seconds", 30));

        nameMaxLength = Math.max(3, c.getInt("room.name-max-length", 24));
        storageAnywhere = c.getBoolean("room.storage-anywhere", false);
        renterCanBuild = c.getBoolean("room.renter-can-build", false);

        maxMembers = Math.max(0, c.getInt("members.max", 5));
        ConfigurationSection rs = c.getConfigurationSection("members.roles");
        if (rs != null) {
            for (String id : rs.getKeys(false)) {
                java.util.EnumSet<RoomPerm> perms = java.util.EnumSet.noneOf(RoomPerm.class);
                for (String key : rs.getStringList(id + ".permissions")) {
                    RoomPerm p = RoomPerm.byKey(key);
                    if (p == null) log.warning("Onbekend recht '" + key + "' in members.roles." + id
                            + " (kies uit door, storage, interact, furnish, manage)");
                    else perms.add(p);
                }
                Material icon = Material.matchMaterial(rs.getString(id + ".icon", "PAPER"));
                roles.put(id.toLowerCase(Locale.ROOT), new Role(id.toLowerCase(Locale.ROOT), rs.getString(id + ".display", id),
                        icon == null ? Material.PAPER : icon, perms));
            }
        }
        if (roles.isEmpty()) {
            roles.put("gast", new Role("gast", "<gray>Gast", Material.OAK_DOOR, java.util.EnumSet.of(RoomPerm.DOOR)));
            roles.put("bewoner", new Role("bewoner", "<green>Bewoner", Material.CHEST,
                    java.util.EnumSet.of(RoomPerm.DOOR, RoomPerm.STORAGE, RoomPerm.INTERACT)));
            roles.put("beheerder", new Role("beheerder", "<gold>Kamer-beheerder", Material.GOLDEN_HELMET,
                    java.util.EnumSet.allOf(RoomPerm.class)));
        }
        String def = c.getString("members.default-role", "bewoner").toLowerCase(Locale.ROOT);
        defaultRole = roles.containsKey(def) ? def : roles.keySet().iterator().next();

        roomNpcEnabled = c.getBoolean("npc.room-npc-enabled", true);
        roomNpcName = c.getString("npc.room-npc-name", "<gold>Conciërge");
        roomNpcSkin = c.getString("npc.room-npc-skin", "");
        roomNpcDespawnSeconds = Math.max(0, c.getInt("npc.room-npc-despawn-seconds", 5));
        receptionName = c.getString("npc.reception-name", "<aqua>Receptie");
        receptionSkin = c.getString("npc.reception-skin", "");

        placementMaxDistance = Math.max(2, c.getInt("placement.max-distance", 6));
        baseSlots = Math.max(0, c.getInt("furniture.base-slots", 4));

        upgradesFollowPlayer = c.getBoolean("upgrades.follow-player", true);
        for (UpgradeType type : UpgradeType.values()) {
            ConfigurationSection s = c.getConfigurationSection("upgrades." + type.key);
            upgrades.put(type.key, UpgradeDef.load(type, s));
        }

        for (Map<?, ?> fx : c.getMapList("atmosphere-effects")) {
            try {
                String id = String.valueOf(fx.get("id"));
                String display = fx.containsKey("display") ? String.valueOf(fx.get("display")) : id;
                Particle particle = Particle.valueOf(String.valueOf(fx.get("particle")).toUpperCase(Locale.ROOT));
                Material icon = Material.matchMaterial(String.valueOf(fx.get("icon")));
                atmosphereEffects.add(new AtmosphereEffect(id, display, particle, icon == null ? Material.GLOWSTONE_DUST : icon));
            } catch (Exception e) {
                log.warning("Ongeldig sfeer-effect in config: " + fx + " (" + e.getMessage() + ")");
            }
        }

        worldGuardEnabled = c.getBoolean("worldguard.enabled", true);
        worldGuardPriority = c.getInt("worldguard.priority", 10);
        ConfigurationSection flags = c.getConfigurationSection("worldguard.flags");
        if (flags != null) {
            for (String k : flags.getKeys(false)) worldGuardFlags.put(k, String.valueOf(flags.get(k)));
        }
    }

    /** "2d", "12h", "30m" -> millis; 0 when invalid. */
    public static long parseDuration(String s) {
        if (s == null) return 0;
        s = s.trim().toLowerCase(Locale.ROOT);
        if (s.length() < 2) return 0;
        long unit = switch (s.charAt(s.length() - 1)) {
            case 'd' -> 86_400_000L;
            case 'h', 'u' -> 3_600_000L;
            case 'm' -> 60_000L;
            default -> 0;
        };
        try {
            return unit == 0 ? 0 : (long) (Double.parseDouble(s.substring(0, s.length() - 1)) * unit);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public UpgradeDef upgrade(UpgradeType type) {
        return upgrades.get(type.key);
    }

    public AtmosphereEffect atmosphere(String id) {
        for (AtmosphereEffect e : atmosphereEffects) if (e.id().equalsIgnoreCase(id)) return e;
        return null;
    }

    public long periodMillis() {
        return periodDays * 86_400_000L;
    }

    public record AtmosphereEffect(String id, String display, Particle particle, Material icon) {}

    /** A named set of member permissions, e.g. "gast" = only the door. */
    public record Role(String id, String display, Material icon, java.util.Set<RoomPerm> perms) {}

    public Role role(String id) {
        return id == null ? null : roles.get(id.toLowerCase(Locale.ROOT));
    }

    /** The preset that has exactly these permissions, or null ("custom"). */
    public Role roleOf(java.util.Set<RoomPerm> perms) {
        for (Role r : roles.values()) if (r.perms().equals(perms)) return r;
        return null;
    }
}
