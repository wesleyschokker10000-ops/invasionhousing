package nl.invasion.housing.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class UpgradeDef {

    public final UpgradeType type;
    public final String display;
    public final Material icon;
    public final List<Level> levels;

    private UpgradeDef(UpgradeType type, String display, Material icon, List<Level> levels) {
        this.type = type;
        this.display = display;
        this.icon = icon;
        this.levels = levels;
    }

    static UpgradeDef load(UpgradeType type, ConfigurationSection s) {
        List<Level> levels = new ArrayList<>();
        String display = type.key;
        Material icon = Material.PAPER;
        if (s != null) {
            display = s.getString("display", type.key);
            Material m = Material.matchMaterial(s.getString("icon", "PAPER"));
            if (m != null) icon = m;
            for (Map<?, ?> map : s.getMapList("levels")) {
                double cost = toDouble(map.get("cost"));
                double value = toDouble(map.get("value"));
                boolean antiBreak = Boolean.parseBoolean(String.valueOf(map.get("anti-break")));
                levels.add(new Level(cost, value, antiBreak));
            }
        }
        if (levels.isEmpty()) levels.add(new Level(0, defaultValue(type), false));
        return new UpgradeDef(type, display, icon, levels);
    }

    private static double defaultValue(UpgradeType t) {
        return switch (t) {
            case STORAGE_ROWS -> 3;
            case STORAGE_PAGES -> 1;
            case DOOR -> 3;
            case SLOTS -> 4;
            case LIGHT, ATMOSPHERE -> 0;
        };
    }

    private static double toDouble(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        try {
            return o == null ? 0 : Double.parseDouble(String.valueOf(o));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public int maxLevel() {
        return levels.size() - 1;
    }

    public Level level(int level) {
        return levels.get(Math.max(0, Math.min(level, maxLevel())));
    }

    public record Level(double cost, double value, boolean antiBreak) {}
}
