package nl.invasion.housing.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Room {

    private final String id;
    private String world;
    private Box bounds;
    /** Direction the room "faces"; local +Z points this way. Used to carry layouts between rooms. */
    private BlockFace facing = BlockFace.SOUTH;
    private final List<BlockPos> doors = new ArrayList<>();
    private BlockPos storageBlock;
    private Location npcLocation;
    private Location exitLocation;
    private double price;
    /** Zone id (zones.yml); null = default zone. */
    private String zone;

    private UUID renter;
    private long rentedSince;
    private long paidUntil;
    private String customName;
    /** Admin-chosen display name, e.g. "Kamer 1" or "Penthouse". */
    private String label;
    /** How many of the configured expiry warnings were already sent this period. */
    private int warnStage;
    private final List<PlacedFurniture> furniture = new ArrayList<>();
    /** Players the renter added, with what each of them may do. */
    private final Map<UUID, EnumSet<RoomPerm>> members = new LinkedHashMap<>();

    /** Storage pages, loaded separately from the database. */
    private final List<ItemStack[]> storage = new ArrayList<>();

    public Room(String id) {
        this.id = id;
    }

    // ------------------------------------------------------------------ geometry

    public World bukkitWorld() {
        return Bukkit.getWorld(world);
    }

    public boolean contains(Location l) {
        return l.getWorld() != null && l.getWorld().getName().equals(world)
                && bounds.containsPoint(l.getX(), l.getY(), l.getZ());
    }

    public boolean containsBlock(World w, int x, int y, int z) {
        return w.getName().equals(world) && bounds.contains(x, y, z);
    }

    public BlockPos anchor() {
        return new BlockPos(Math.floorDiv(bounds.minX() + bounds.maxX(), 2), bounds.minY(),
                Math.floorDiv(bounds.minZ() + bounds.maxZ(), 2));
    }

    /** Number of 90° clockwise steps from SOUTH to the room facing. */
    public int facingSteps() {
        return switch (facing) {
            case WEST -> 1;
            case NORTH -> 2;
            case EAST -> 3;
            default -> 0;
        };
    }

    public BlockPos toWorld(int lx, int ly, int lz) {
        int[] r = rotate(lx, lz, facingSteps());
        BlockPos a = anchor();
        return new BlockPos(a.x() + r[0], a.y() + ly, a.z() + r[1]);
    }

    public BlockPos toLocal(int wx, int wy, int wz) {
        BlockPos a = anchor();
        int[] r = rotate(wx - a.x(), wz - a.z(), (4 - facingSteps()) % 4);
        return new BlockPos(r[0], wy - a.y(), r[1]);
    }

    public int toWorldRotation(int localRotation) {
        return Math.floorMod(localRotation + facingSteps() * 90, 360);
    }

    public int toLocalRotation(int worldRotation) {
        return Math.floorMod(worldRotation - facingSteps() * 90, 360);
    }

    /** Rotates (x,z) clockwise (same direction as Minecraft yaw) by steps*90 degrees. */
    private static int[] rotate(int x, int z, int steps) {
        return switch (Math.floorMod(steps, 4)) {
            case 1 -> new int[]{-z, x};
            case 2 -> new int[]{-x, -z};
            case 3 -> new int[]{z, -x};
            default -> new int[]{x, z};
        };
    }

    // ------------------------------------------------------------------ state helpers

    public boolean isRented() {
        return renter != null;
    }

    public boolean isMember(UUID uuid) {
        return uuid != null && members.containsKey(uuid);
    }

    /** Renter or member (with any permission). */
    public boolean hasAccess(UUID uuid) {
        return uuid != null && (uuid.equals(renter) || members.containsKey(uuid));
    }

    /** The renter may do everything; members only what they were given. */
    public boolean can(UUID uuid, RoomPerm perm) {
        if (uuid == null) return false;
        if (uuid.equals(renter)) return true;
        Set<RoomPerm> perms = members.get(uuid);
        return perms != null && perms.contains(perm);
    }

    public Set<RoomPerm> perms(UUID uuid) {
        if (uuid != null && uuid.equals(renter)) return EnumSet.allOf(RoomPerm.class);
        Set<RoomPerm> perms = members.get(uuid);
        return perms == null ? EnumSet.noneOf(RoomPerm.class) : perms;
    }

    public boolean isDoor(BlockPos p) {
        for (BlockPos d : doors) {
            if (d.equals(p) || d.add(0, 1, 0).equals(p)) return true;
        }
        return false;
    }

    public BlockPos doorAt(BlockPos p) {
        for (BlockPos d : doors) {
            if (d.equals(p) || d.add(0, 1, 0).equals(p)) return d;
        }
        return null;
    }

    public String displayName() {
        if (customName != null && !customName.isBlank()) return customName;
        return defaultName();
    }

    /** Label, or "Kamer 12" for an id like "kamer12" / "suite-12", or "Kamer <id>". */
    public String defaultName() {
        if (label != null && !label.isBlank()) return label;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)$").matcher(id);
        return "Kamer " + (m.find() ? m.group(1) : id);
    }

    public PlacedFurniture furnitureIn(String category) {
        for (PlacedFurniture f : furniture) if (f.category().equalsIgnoreCase(category)) return f;
        return null;
    }

    public void resetRental() {
        renter = null;
        rentedSince = 0;
        paidUntil = 0;
        customName = null;
        warnStage = 0;
        furniture.clear();
        storage.clear();
        members.clear();
    }

    // ------------------------------------------------------------------ serialization

    public String toYaml() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("world", world);
        y.set("bounds", List.of(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ()));
        y.set("facing", facing.name());
        y.set("doors", doors.stream().map(BlockPos::toString).toList());
        y.set("storage", storageBlock == null ? null : storageBlock.toString());
        y.set("npc", npcLocation);
        y.set("exit", exitLocation);
        y.set("price", price);
        y.set("zone", zone);
        y.set("renter", renter == null ? null : renter.toString());
        y.set("rented-since", rentedSince);
        y.set("paid-until", paidUntil);
        y.set("name", customName);
        y.set("label", label);
        y.set("warn-stage", warnStage);
        y.set("furniture", furniture.stream().map(PlacedFurniture::serialize).toList());
        y.set("members", members.entrySet().stream().map(e -> e.getKey() + ";" + RoomPerm.serialize(e.getValue())).toList());
        return y.saveToString();
    }

    public static Room fromYaml(String id, String text) throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(text);
        Room r = new Room(id);
        r.world = y.getString("world");
        List<Integer> b = y.getIntegerList("bounds");
        r.bounds = Box.of(b.get(0), b.get(1), b.get(2), b.get(3), b.get(4), b.get(5));
        try {
            r.facing = BlockFace.valueOf(y.getString("facing", "SOUTH"));
        } catch (IllegalArgumentException e) {
            r.facing = BlockFace.SOUTH;
        }
        for (String s : y.getStringList("doors")) r.doors.add(BlockPos.parse(s));
        r.storageBlock = BlockPos.parse(y.getString("storage"));
        r.npcLocation = y.getLocation("npc");
        r.exitLocation = y.getLocation("exit");
        r.price = y.getDouble("price");
        r.zone = y.getString("zone");
        String renter = y.getString("renter");
        r.renter = renter == null ? null : UUID.fromString(renter);
        r.rentedSince = y.getLong("rented-since");
        r.paidUntil = y.getLong("paid-until");
        r.customName = y.getString("name");
        r.label = y.getString("label");
        r.warnStage = y.getInt("warn-stage", y.getBoolean("warned") ? 1 : 0);
        for (String s : y.getStringList("furniture")) {
            PlacedFurniture f = PlacedFurniture.parse(s);
            if (f != null) r.furniture.add(f);
        }
        for (String s : y.getStringList("members")) {
            try {
                String[] p = s.split(";", 2);
                // v1.1 stored only the uuid: those members could open the door and use the safe
                EnumSet<RoomPerm> perms = p.length > 1 ? RoomPerm.parse(p[1])
                        : EnumSet.of(RoomPerm.DOOR, RoomPerm.STORAGE, RoomPerm.INTERACT);
                r.members.put(UUID.fromString(p[0]), perms);
            } catch (IllegalArgumentException ignored) {
                // corrupt entry
            }
        }
        return r;
    }

    // ------------------------------------------------------------------ getters / setters

    public String id() { return id; }
    public String world() { return world; }
    public void world(String world) { this.world = world; }
    public Box bounds() { return bounds; }
    public void bounds(Box bounds) { this.bounds = bounds; }
    public BlockFace facing() { return facing; }
    public void facing(BlockFace facing) { this.facing = facing; }
    public List<BlockPos> doors() { return doors; }
    public BlockPos storageBlock() { return storageBlock; }
    public void storageBlock(BlockPos p) { this.storageBlock = p; }
    public Location npcLocation() { return npcLocation; }
    public void npcLocation(Location l) { this.npcLocation = l; }
    public Location exitLocation() { return exitLocation; }
    public void exitLocation(Location l) { this.exitLocation = l; }
    public double price() { return price; }
    public void price(double price) { this.price = price; }
    public String zone() { return zone; }
    public void zone(String zone) { this.zone = zone; }
    public UUID renter() { return renter; }
    public void renter(UUID renter) { this.renter = renter; }
    public long rentedSince() { return rentedSince; }
    public void rentedSince(long t) { this.rentedSince = t; }
    public long paidUntil() { return paidUntil; }
    public void paidUntil(long t) { this.paidUntil = t; }
    public String customName() { return customName; }
    public void customName(String n) { this.customName = n; }
    public String label() { return label; }
    public void label(String l) { this.label = l; }
    public int warnStage() { return warnStage; }
    public void warnStage(int s) { this.warnStage = s; }
    public List<PlacedFurniture> furniture() { return furniture; }
    public Map<UUID, EnumSet<RoomPerm>> members() { return members; }
    public List<ItemStack[]> storage() { return storage; }
}
