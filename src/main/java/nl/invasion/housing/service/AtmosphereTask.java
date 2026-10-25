package nl.invasion.housing.service;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.config.Settings.AtmosphereEffect;
import nl.invasion.housing.model.Box;
import nl.invasion.housing.model.PlayerData;
import nl.invasion.housing.model.Room;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

/** Ambient particles in rooms whose renter bought the "sfeer" upgrade and is inside. */
public final class AtmosphereTask implements Runnable {

    private final InvasionHousing plugin;

    public AtmosphereTask(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        var effects = plugin.settings().atmosphereEffects;
        for (Room room : plugin.rooms().all()) {
            if (!room.isRented()) continue;
            Player renter = Bukkit.getPlayer(room.renter());
            if (renter == null || !room.contains(renter.getLocation())) continue;
            PlayerData d = plugin.players().get(room.renter());
            AtmosphereEffect fx = plugin.settings().atmosphere(d.atmosphere());
            if (fx == null || effects.indexOf(fx) >= plugin.upgrades().atmosphereCount(room.renter())) continue;
            World w = room.bukkitWorld();
            Box b = room.bounds();
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int i = 0; i < 6; i++) {
                double x = b.minX() + 1 + r.nextDouble() * Math.max(1, b.maxX() - b.minX() - 1);
                double y = b.minY() + 1 + r.nextDouble() * Math.max(1, b.maxY() - b.minY() - 1);
                double z = b.minZ() + 1 + r.nextDouble() * Math.max(1, b.maxZ() - b.minZ() - 1);
                try {
                    w.spawnParticle(fx.particle(), x, y, z, 1, 0, 0, 0, 0);
                } catch (IllegalArgumentException ignored) {
                    // particle needs data; not supported for atmosphere
                }
            }
        }
    }
}
