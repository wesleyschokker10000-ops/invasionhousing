package nl.invasion.housing.model;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Immutable integer block position (world-less). */
public record BlockPos(int x, int y, int z) {

    public static BlockPos of(Block b) {
        return new BlockPos(b.getX(), b.getY(), b.getZ());
    }

    public static BlockPos of(Location l) {
        return new BlockPos(l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }

    public static BlockPos parse(String s) {
        if (s == null || s.isEmpty()) return null;
        String[] p = s.split(",");
        return new BlockPos(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()));
    }

    public BlockPos add(int dx, int dy, int dz) {
        return new BlockPos(x + dx, y + dy, z + dz);
    }

    public Block block(World w) {
        return w.getBlockAt(x, y, z);
    }

    @Override
    public String toString() {
        return x + "," + y + "," + z;
    }
}
