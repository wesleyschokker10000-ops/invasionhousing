package nl.invasion.housing.service;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.hook.SchematicService.Footprint;
import nl.invasion.housing.model.BlockPos;
import nl.invasion.housing.model.Box;
import nl.invasion.housing.model.FurnitureVariant;
import nl.invasion.housing.model.PlacedFurniture;
import nl.invasion.housing.model.PlayerData;
import nl.invasion.housing.model.Room;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class FurnitureService {

    public enum Check { OK, OUT_OF_ROOM, OVERLAP, BLOCKED, NO_SCHEMATIC, NO_SLOTS, ZONE }

    public record Validation(Check result, Box box) {
        public boolean ok() {
            return result == Check.OK;
        }
    }

    private final InvasionHousing plugin;

    public FurnitureService(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    public Footprint footprint(FurnitureVariant v, int worldRotation) {
        try {
            return plugin.schematics().footprint(v.schematic, worldRotation);
        } catch (IOException e) {
            return null;
        }
    }

    public Box boxOf(Room room, PlacedFurniture pf) {
        FurnitureVariant v = plugin.catalog().variant(pf.variantId());
        if (v == null) return null;
        Footprint fp = footprint(v, room.toWorldRotation(pf.rotation()));
        if (fp == null || fp.isEmpty()) return null;
        return fp.at(room.toWorld(pf.lx(), pf.ly(), pf.lz()));
    }

    /**
     * Can {@code v} be pasted at {@code target} (world coords, world rotation)? Furniture of the same
     * category is ignored because it gets replaced.
     */
    public Validation validate(Room room, FurnitureVariant v, BlockPos target, int worldRotation) {
        Footprint fp = footprint(v, worldRotation);
        if (fp == null || fp.isEmpty()) return new Validation(Check.NO_SCHEMATIC, null);
        Box box = fp.at(target);
        if (!room.bounds().contains(box)) return new Validation(Check.OUT_OF_ROOM, box);

        if (plugin.zones().blockReason(room, v) != null) return new Validation(Check.ZONE, box);
        if (room.furnitureIn(v.category) == null && room.furniture().size() >= plugin.zones().slots(room)) {
            return new Validation(Check.NO_SLOTS, box);
        }

        Box replaced = null;
        for (PlacedFurniture other : room.furniture()) {
            Box ob = boxOf(room, other);
            if (ob == null) continue;
            if (other.category().equalsIgnoreCase(v.category)) {
                replaced = ob;
                continue;
            }
            if (ob.intersects(box)) return new Validation(Check.OVERLAP, box);
        }

        World w = room.bukkitWorld();
        if (w == null) return new Validation(Check.BLOCKED, box);
        for (int[] o : fp.offsets()) {
            int x = target.x() + o[0], y = target.y() + o[1], z = target.z() + o[2];
            BlockPos p = new BlockPos(x, y, z);
            if (plugin.rooms().isProtectedSpot(room, p)) return new Validation(Check.BLOCKED, box);
            if (replaced != null && replaced.contains(p)) continue;
            Material m = w.getBlockAt(x, y, z).getType();
            if (!m.isAir() && m != Material.LIGHT) return new Validation(Check.BLOCKED, box);
        }
        return new Validation(Check.OK, box);
    }

    /** Places (or moves/replaces) furniture, saves the room + the player's layout and rebuilds. */
    public Validation place(Room room, Player player, FurnitureVariant v, BlockPos target, int worldRotation) {
        Validation val = validate(room, v, target, worldRotation);
        if (!val.ok()) return val;
        room.furniture().removeIf(f -> f.category().equalsIgnoreCase(v.category));
        BlockPos local = room.toLocal(target.x(), target.y(), target.z());
        PlacedFurniture pf = new PlacedFurniture(v.category, v.id, local.x(), local.y(), local.z(),
                room.toLocalRotation(worldRotation));
        room.furniture().add(pf);
        plugin.rooms().save(room);

        // the layout belongs to the renter, also when a member placed it
        PlayerData data = plugin.players().get(room.renter());
        data.layout().put(v.category, pf);
        plugin.players().save(data);

        plugin.rooms().rebuild(room);
        return val;
    }

    public boolean remove(Room room, String category) {
        boolean removed = room.furniture().removeIf(f -> f.category().equalsIgnoreCase(category));
        if (!removed) return false;
        plugin.rooms().save(room);
        if (room.renter() != null) {
            PlayerData data = plugin.players().get(room.renter());
            data.layout().remove(category);
            plugin.players().save(data);
        }
        plugin.rooms().rebuild(room);
        return true;
    }

    /** @param missing display names (MiniMessage) of saved pieces that could not be placed */
    public record LayoutResult(int placed, int total, List<String> missing) {}

    /**
     * Re-creates the player's saved layout in a (fresh) room. Pieces that don't fit or aren't owned
     * anymore are skipped and reported; they stay in the saved layout.
     */
    public LayoutResult applyLayout(Room room, Player player) {
        PlayerData data = plugin.players().get(player.getUniqueId());
        int placed = 0, total = data.layout().size();
        List<String> missing = new ArrayList<>();
        for (PlacedFurniture pf : data.layout().values()) {
            FurnitureVariant v = plugin.catalog().variant(pf.variantId());
            if (v == null) continue;
            BlockPos target = room.toWorld(pf.lx(), pf.ly(), pf.lz());
            if (!plugin.catalog().owns(player, data, v) || !validate(room, v, target, room.toWorldRotation(pf.rotation())).ok()) {
                missing.add(v.display);
                continue;
            }
            room.furniture().add(pf);
            placed++;
        }
        if (placed > 0) {
            plugin.rooms().save(room);
            plugin.rooms().rebuild(room);
        }
        return new LayoutResult(placed, total, missing);
    }
}
