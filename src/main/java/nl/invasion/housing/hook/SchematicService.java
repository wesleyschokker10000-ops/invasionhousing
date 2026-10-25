package nl.invasion.housing.hook;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.EmptyClipboardException;
import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardWriter;
import com.sk89q.worldedit.extent.transform.BlockTransformExtent;
import com.sk89q.worldedit.function.operation.ForwardExtentCopy;
import com.sk89q.worldedit.function.operation.Operation;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.Vector3;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.block.BlockState;
import nl.invasion.housing.model.BlockPos;
import nl.invasion.housing.model.Box;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All WorldEdit / FAWE access lives here. */
public final class SchematicService {

    private final File schematicDir;
    private final File snapshotDir;
    private final Map<String, Clipboard> cache = new HashMap<>();
    private final Map<String, Footprint> footprints = new HashMap<>();

    public SchematicService(File dataFolder) {
        schematicDir = new File(dataFolder, "schematics");
        snapshotDir = new File(dataFolder, "snapshots");
        schematicDir.mkdirs();
        snapshotDir.mkdirs();
    }

    public File schematicDir() {
        return schematicDir;
    }

    public void clearCache() {
        cache.clear();
        footprints.clear();
    }

    // ------------------------------------------------------------------ loading

    public Clipboard load(String fileName) throws IOException {
        Clipboard c = cache.get(fileName);
        if (c != null) return c;
        File f = new File(schematicDir, fileName);
        if (!f.exists()) throw new IOException("Schematic niet gevonden: " + f.getName());
        c = read(f);
        cache.put(fileName, c);
        return c;
    }

    private static Clipboard read(File f) throws IOException {
        ClipboardFormat format = ClipboardFormats.findByFile(f);
        if (format == null) throw new IOException("Onbekend schematic formaat: " + f.getName());
        try (ClipboardReader reader = format.getReader(new FileInputStream(f))) {
            return reader.read();
        }
    }

    private static ClipboardFormat writeFormat() {
        for (String alias : new String[]{"sponge", "schem", "fast", "sponge.3", "sponge.2"}) {
            ClipboardFormat f = ClipboardFormats.findByAlias(alias);
            if (f != null) return f;
        }
        throw new IllegalStateException("Geen schematic formaat beschikbaar om te schrijven");
    }

    private static void write(Clipboard clipboard, File f) throws IOException {
        try (ClipboardWriter w = writeFormat().getWriter(new FileOutputStream(f))) {
            w.write(clipboard);
        }
    }

    // ------------------------------------------------------------------ admin helpers

    /** Saves the admin's current WorldEdit clipboard as a furniture schematic. */
    public void saveClipboardOf(Player player, String fileName) throws IOException, EmptyClipboardException {
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(BukkitAdapter.adapt(player));
        ClipboardHolder holder = session.getClipboard();
        write(holder.getClipboard(), new File(schematicDir, fileName));
        cache.remove(fileName);
        footprints.keySet().removeIf(k -> k.startsWith(fileName + "@"));
    }

    /** The admin's WorldEdit cuboid selection, or null. */
    public Box selection(Player player) {
        try {
            LocalSession session = WorldEdit.getInstance().getSessionManager().get(BukkitAdapter.adapt(player));
            Region r = session.getSelection(BukkitAdapter.adapt(player.getWorld()));
            BlockVector3 min = r.getMinimumPoint();
            BlockVector3 max = r.getMaximumPoint();
            return Box.of(min.x(), min.y(), min.z(), max.x(), max.y(), max.z());
        } catch (IncompleteRegionException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ room snapshots

    public File snapshotFile(String roomId) {
        return new File(snapshotDir, roomId + ".schem");
    }

    public void takeSnapshot(String roomId, World world, Box box) throws IOException, WorldEditException {
        com.sk89q.worldedit.world.World w = BukkitAdapter.adapt(world);
        BlockVector3 min = BlockVector3.at(box.minX(), box.minY(), box.minZ());
        CuboidRegion region = new CuboidRegion(w, min, BlockVector3.at(box.maxX(), box.maxY(), box.maxZ()));
        BlockArrayClipboard clipboard = new BlockArrayClipboard(region);
        clipboard.setOrigin(min);
        try (EditSession es = WorldEdit.getInstance().newEditSession(w)) {
            ForwardExtentCopy copy = new ForwardExtentCopy(es, region, clipboard, min);
            copy.setCopyingEntities(true);
            Operations.complete(copy);
        }
        write(clipboard, snapshotFile(roomId));
        cache.remove("#snapshot:" + roomId);
    }

    public boolean restoreSnapshot(String roomId, World world, Box box) throws IOException, WorldEditException {
        File f = snapshotFile(roomId);
        if (!f.exists()) return false;
        Clipboard c = cache.get("#snapshot:" + roomId);
        if (c == null) {
            c = read(f);
            cache.put("#snapshot:" + roomId, c);
        }
        try (EditSession es = WorldEdit.getInstance().newEditSession(BukkitAdapter.adapt(world))) {
            Operation op = new ClipboardHolder(c).createPaste(es)
                    .to(BlockVector3.at(box.minX(), box.minY(), box.minZ()))
                    .ignoreAirBlocks(false)
                    .copyEntities(true)
                    .build();
            Operations.complete(op);
        }
        return true;
    }

    public void deleteSnapshot(String roomId) {
        snapshotFile(roomId).delete();
        cache.remove("#snapshot:" + roomId);
    }

    // ------------------------------------------------------------------ furniture

    public void paste(World world, String fileName, BlockPos at, int rotation) throws IOException, WorldEditException {
        Clipboard c = load(fileName);
        try (EditSession es = WorldEdit.getInstance().newEditSession(BukkitAdapter.adapt(world))) {
            ClipboardHolder holder = new ClipboardHolder(c);
            holder.setTransform(new AffineTransform().rotateY(-rotation));
            Operation op = holder.createPaste(es)
                    .to(BlockVector3.at(at.x(), at.y(), at.z()))
                    .ignoreAirBlocks(true)
                    .copyEntities(true)
                    .build();
            Operations.complete(op);
        }
    }

    /** Non-air block offsets (relative to the paste position) for a rotation, cached. */
    public Footprint footprint(String fileName, int rotation) throws IOException {
        String key = fileName + "@" + rotation;
        Footprint fp = footprints.get(key);
        if (fp != null) return fp;
        Clipboard c = load(fileName);
        AffineTransform t = new AffineTransform().rotateY(-rotation);
        BlockVector3 origin = c.getOrigin();
        List<int[]> offsets = new ArrayList<>();
        List<BlockData> blocks = new ArrayList<>();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockVector3 pos : c.getRegion()) {
            BlockState state = c.getBlock(pos);
            if (state.getBlockType().getMaterial().isAir()) continue;
            Vector3 v = t.apply(pos.subtract(origin).toVector3());
            int x = (int) Math.round(v.x()), y = (int) Math.round(v.y()), z = (int) Math.round(v.z());
            offsets.add(new int[]{x, y, z});
            BlockData data;
            try {
                data = BukkitAdapter.adapt(BlockTransformExtent.transform(state, t));
            } catch (Exception e) {
                data = BukkitAdapter.adapt(state);
            }
            blocks.add(data);
            minX = Math.min(minX, x); minY = Math.min(minY, y); minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x); maxY = Math.max(maxY, y); maxZ = Math.max(maxZ, z);
        }
        fp = offsets.isEmpty() ? new Footprint(List.of(), List.of(), new Box(0, 0, 0, 0, 0, 0))
                : new Footprint(offsets, blocks, new Box(minX, minY, minZ, maxX, maxY, maxZ));
        footprints.put(key, fp);
        return fp;
    }

    /**
     * @param offsets non-air blocks relative to the paste point
     * @param blocks  rotated block data per offset (same order), used for the ghost preview
     * @param bounds  bounding box of the offsets
     */
    public record Footprint(List<int[]> offsets, List<BlockData> blocks, Box bounds) {
        public Box at(BlockPos p) {
            return new Box(p.x() + bounds.minX(), p.y() + bounds.minY(), p.z() + bounds.minZ(),
                    p.x() + bounds.maxX(), p.y() + bounds.maxY(), p.z() + bounds.maxZ());
        }

        public boolean isEmpty() {
            return offsets.isEmpty();
        }
    }
}
