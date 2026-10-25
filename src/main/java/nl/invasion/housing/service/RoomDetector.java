package nl.invasion.housing.service;

import nl.invasion.housing.model.BlockPos;
import nl.invasion.housing.model.Box;
import nl.invasion.housing.model.Room;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.type.Door;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds doors, the safe block, an NPC spot and the facing of a room automatically, and can split a
 * whole hotel wing into rooms by flood-filling the air behind every door.
 */
public final class RoomDetector {

    private RoomDetector() { }

    /** Fills doors/storage/npc/facing/exit of {@code room} where they are still empty. Returns a report. */
    public static List<String> detect(Room room, World w) {
        List<String> report = new ArrayList<>();
        Box b = room.bounds();

        if (room.doors().isEmpty()) {
            for (BlockPos d : findDoors(w, b)) room.doors().add(d);
            report.add(room.doors().isEmpty() ? "<red>geen deur gevonden" : "<green>" + room.doors().size() + " deur(en)");
        }

        BlockPos door = room.doors().isEmpty() ? null : room.doors().get(0);
        if (door != null) {
            BlockFace inward = inward(b, door);
            if (inward != null) {
                room.facing(inward);
                report.add("<green>richting " + inward.name().toLowerCase());
                Block exit = w.getBlockAt(door.x(), door.y(), door.z()).getRelative(inward.getOppositeFace(), 2);
                if (!passable(exit)) exit = exit.getRelative(inward, 1);
                room.exitLocation(center(exit, inward));
            }
        }

        if (room.storageBlock() == null) {
            BlockPos s = findStorage(w, b);
            room.storageBlock(s);
            report.add(s == null ? "<red>geen kluis (kist/vat) gevonden" : "<green>kluis op " + s);
        }

        if (room.npcLocation() == null) {
            Location npc = findNpcSpot(w, room, door);
            room.npcLocation(npc);
            report.add(npc == null ? "<gold>geen NPC-plek gevonden" : "<green>NPC-plek gevonden");
        }
        return report;
    }

    private static Location center(Block b, BlockFace look) {
        float yaw = switch (look) {
            case SOUTH -> 0;
            case WEST -> 90;
            case NORTH -> 180;
            default -> 270;
        };
        return new Location(b.getWorld(), b.getX() + 0.5, b.getY(), b.getZ() + 0.5, yaw, 0);
    }

    /** Lower halves of doors / trapdoors / gates on the bounds' outer ring (or just outside it). */
    public static List<BlockPos> findDoors(World w, Box b) {
        List<BlockPos> out = new ArrayList<>();
        for (int y = b.minY(); y <= b.maxY(); y++) {
            for (int x = b.minX() - 1; x <= b.maxX() + 1; x++) {
                for (int z = b.minZ() - 1; z <= b.maxZ() + 1; z++) {
                    boolean ring = x <= b.minX() || x >= b.maxX() || z <= b.minZ() || z >= b.maxZ();
                    if (!ring) continue;
                    Block block = w.getBlockAt(x, y, z);
                    if (!(block.getBlockData() instanceof Openable)) continue;
                    if (block.getBlockData() instanceof Bisected bi && bi.getHalf() == Bisected.Half.TOP) continue;
                    if (block.getBlockData() instanceof org.bukkit.block.data.type.TrapDoor) continue;
                    out.add(BlockPos.of(block));
                }
            }
        }
        return out;
    }

    /** Direction from the door into the room, or null if the door isn't on a side. */
    static BlockFace inward(Box b, BlockPos d) {
        if (d.x() <= b.minX()) return BlockFace.EAST;
        if (d.x() >= b.maxX()) return BlockFace.WEST;
        if (d.z() <= b.minZ()) return BlockFace.SOUTH;
        if (d.z() >= b.maxZ()) return BlockFace.NORTH;
        return null;
    }

    private static BlockPos findStorage(World w, Box b) {
        BlockPos chest = null;
        for (int y = b.minY(); y <= b.maxY(); y++)
            for (int x = b.minX(); x <= b.maxX(); x++)
                for (int z = b.minZ(); z <= b.maxZ(); z++) {
                    Material m = w.getBlockAt(x, y, z).getType();
                    if (m == Material.BARREL) return new BlockPos(x, y, z);
                    if (chest == null && (m == Material.CHEST || m == Material.TRAPPED_CHEST)) chest = new BlockPos(x, y, z);
                }
        return chest;
    }

    /** Standable air spot inside the room, as far from the door as possible, not next to the safe. */
    private static Location findNpcSpot(World w, Room room, BlockPos door) {
        Box b = room.bounds();
        Block best = null;
        double bestDist = -1;
        for (int y = b.minY() + 1; y < b.maxY(); y++)
            for (int x = b.minX() + 1; x < b.maxX(); x++)
                for (int z = b.minZ() + 1; z < b.maxZ(); z++) {
                    Block feet = w.getBlockAt(x, y, z);
                    if (!feet.getType().isAir() || !feet.getRelative(BlockFace.UP).getType().isAir()) continue;
                    if (!feet.getRelative(BlockFace.DOWN).getType().isSolid()) continue;
                    BlockPos p = BlockPos.of(feet);
                    if (room.storageBlock() != null && Math.abs(p.x() - room.storageBlock().x()) + Math.abs(p.z() - room.storageBlock().z()) <= 1
                            && p.y() == room.storageBlock().y()) continue;
                    double dist = door == null ? 0 : Math.hypot(x - door.x(), z - door.z());
                    if (dist > bestDist) {
                        bestDist = dist;
                        best = feet;
                    }
                }
        if (best == null) return null;
        // look towards the door
        Location l = best.getLocation().add(0.5, 0, 0.5);
        if (door != null) l.setDirection(new org.bukkit.util.Vector(door.x() + 0.5 - l.getX(), 0, door.z() + 0.5 - l.getZ()));
        return l;
    }

    private static boolean passable(Block b) {
        Material m = b.getType();
        return m.isAir() || (!m.isSolid() && !(b.getBlockData() instanceof Openable));
    }

    // ------------------------------------------------------------------ bulk

    /** A room found behind a door: its bounds (walls included) and that door. */
    public record Found(Box bounds, BlockPos door) {}

    /**
     * Scans a selection for doors and flood-fills the air on both sides of each one. The smaller,
     * fully enclosed side is the room. The bounds include walls, floor and ceiling.
     */
    public static List<Found> scan(World w, Box sel, int maxVolume) {
        List<Found> out = new ArrayList<>();
        Set<Long> claimed = new HashSet<>();
        List<Block> doors = new ArrayList<>();
        for (int y = sel.minY(); y <= sel.maxY(); y++)
            for (int x = sel.minX(); x <= sel.maxX(); x++)
                for (int z = sel.minZ(); z <= sel.maxZ(); z++) {
                    Block b = w.getBlockAt(x, y, z);
                    if (b.getBlockData() instanceof Door d && d.getHalf() == Bisected.Half.BOTTOM) doors.add(b);
                }
        doors.sort(Comparator.comparingInt(Block::getX).thenComparingInt(Block::getZ).thenComparingInt(Block::getY));

        for (Block door : doors) {
            Door data = (Door) door.getBlockData();
            BlockFace f = data.getFacing();
            Set<Long> best = null;
            for (BlockFace side : new BlockFace[]{f, f.getOppositeFace()}) {
                Set<Long> fill = flood(w, door.getRelative(side), sel, maxVolume);
                if (fill == null) continue;
                if (best == null || fill.size() < best.size()) best = fill;
            }
            if (best == null || best.isEmpty()) continue;
            boolean overlap = false;
            for (long k : best) if (claimed.contains(k)) { overlap = true; break; }
            if (overlap) continue;
            claimed.addAll(best);
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            for (long k : best) {
                int[] p = unpack(k);
                minX = Math.min(minX, p[0]); minY = Math.min(minY, p[1]); minZ = Math.min(minZ, p[2]);
                maxX = Math.max(maxX, p[0]); maxY = Math.max(maxY, p[1]); maxZ = Math.max(maxZ, p[2]);
            }
            out.add(new Found(new Box(minX - 1, minY - 1, minZ - 1, maxX + 1, maxY + 1, maxZ + 1), BlockPos.of(door)));
        }
        return out;
    }

    /** Air flood fill; null when it leaks out of the selection or grows beyond maxVolume. */
    private static Set<Long> flood(World w, Block start, Box sel, int maxVolume) {
        if (!passable(start)) return null;
        Set<Long> seen = new HashSet<>();
        ArrayDeque<Block> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(pack(start.getX(), start.getY(), start.getZ()));
        BlockFace[] dirs = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN};
        while (!queue.isEmpty()) {
            Block b = queue.poll();
            for (BlockFace d : dirs) {
                Block n = b.getRelative(d);
                if (!passable(n)) continue;
                if (!sel.contains(n.getX(), n.getY(), n.getZ())) return null;
                if (seen.add(pack(n.getX(), n.getY(), n.getZ()))) {
                    if (seen.size() > maxVolume) return null;
                    queue.add(n);
                }
            }
        }
        return seen;
    }

    private static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    private static int[] unpack(long k) {
        int x = (int) (k >> 38);
        int z = (int) (k << 26 >> 38);
        int y = (int) (k << 52 >> 52);
        return new int[]{x, y, z};
    }
}
