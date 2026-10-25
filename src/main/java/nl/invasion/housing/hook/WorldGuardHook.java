package nl.invasion.housing.hook;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.FlagContext;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import nl.invasion.housing.config.Settings;
import nl.invasion.housing.model.Box;
import nl.invasion.housing.model.Room;
import org.bukkit.World;

import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/** Optional: mirrors every room as a WorldGuard region (flags + renter as member). */
public final class WorldGuardHook {

    private final Logger log;

    public WorldGuardHook(Logger log) {
        this.log = log;
    }

    private static String regionId(Room room) {
        return "ih_" + room.id().toLowerCase().replaceAll("[^a-z0-9_\\-]", "_");
    }

    private RegionManager manager(Room room) {
        World w = room.bukkitWorld();
        if (w == null) return null;
        return WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(w));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void sync(Room room, Settings settings) {
        RegionManager rm = manager(room);
        if (rm == null) return;
        Box b = room.bounds();
        ProtectedCuboidRegion region = new ProtectedCuboidRegion(regionId(room),
                BlockVector3.at(b.minX(), b.minY(), b.minZ()), BlockVector3.at(b.maxX(), b.maxY(), b.maxZ()));
        region.setPriority(settings.worldGuardPriority);
        for (Map.Entry<String, String> e : settings.worldGuardFlags.entrySet()) {
            Flag<?> flag = Flags.fuzzyMatchFlag(WorldGuard.getInstance().getFlagRegistry(), e.getKey());
            if (flag == null) {
                log.warning("Onbekende WorldGuard flag in config: " + e.getKey());
                continue;
            }
            try {
                Object value = flag.parseInput(FlagContext.create().setInput(e.getValue()).setObject("region", region).build());
                region.setFlag((Flag) flag, value);
            } catch (Exception ex) {
                log.warning("Ongeldige waarde voor flag " + e.getKey() + ": " + e.getValue());
            }
        }
        UUID renter = room.renter();
        if (renter != null) region.getMembers().addPlayer(renter);
        for (UUID member : room.members().keySet()) region.getMembers().addPlayer(member);
        rm.addRegion(region);
    }

    public void remove(Room room) {
        RegionManager rm = manager(room);
        if (rm == null) return;
        ProtectedRegion r = rm.getRegion(regionId(room));
        if (r != null) rm.removeRegion(r.getId());
    }
}
