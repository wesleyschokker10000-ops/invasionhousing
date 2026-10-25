package nl.invasion.housing.service;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.config.UpgradeDef;
import nl.invasion.housing.config.UpgradeType;
import nl.invasion.housing.model.PlayerData;

import java.util.UUID;

/** Resolves upgrade levels to their effective values. Upgrades are stored on the player. */
public final class UpgradeService {

    private final InvasionHousing plugin;

    public UpgradeService(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    public int level(UUID player, UpgradeType type) {
        if (player == null) return 0;
        UpgradeDef def = plugin.settings().upgrade(type);
        return Math.min(plugin.players().get(player).upgradeLevel(type.key), def.maxLevel());
    }

    public UpgradeDef.Level current(UUID player, UpgradeType type) {
        return plugin.settings().upgrade(type).level(level(player, type));
    }

    public double value(UUID player, UpgradeType type) {
        return current(player, type).value();
    }

    public int storageRows(UUID player) {
        return (int) Math.max(1, Math.min(5, value(player, UpgradeType.STORAGE_ROWS)));
    }

    public int storagePages(UUID player) {
        return (int) Math.max(1, value(player, UpgradeType.STORAGE_PAGES));
    }

    public int doorOpenSeconds(UUID player) {
        double v = value(player, UpgradeType.DOOR);
        return v <= 0 ? plugin.settings().defaultDoorOpenSeconds : (int) v;
    }

    public boolean doorAntiBreak(UUID player) {
        UpgradeDef def = plugin.settings().upgrade(UpgradeType.DOOR);
        int lvl = level(player, UpgradeType.DOOR);
        for (int i = 0; i <= lvl; i++) if (def.level(i).antiBreak()) return true;
        return false;
    }

    public int slots(UUID player) {
        double v = value(player, UpgradeType.SLOTS);
        return v <= 0 ? plugin.settings().baseSlots : (int) v;
    }

    public int lightLevel(UUID player) {
        return (int) Math.max(0, Math.min(15, value(player, UpgradeType.LIGHT)));
    }

    public int atmosphereCount(UUID player) {
        return (int) Math.max(0, value(player, UpgradeType.ATMOSPHERE));
    }

    public void set(PlayerData d, UpgradeType type, int level) {
        d.upgrades().put(type.key, Math.max(0, Math.min(level, plugin.settings().upgrade(type).maxLevel())));
        plugin.players().save(d);
    }
}
