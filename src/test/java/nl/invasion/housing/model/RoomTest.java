package nl.invasion.housing.model;

import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.EnumSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomTest {

    private static Room room(BlockFace facing) {
        Room r = new Room("kamer12");
        r.world("world");
        r.bounds(Box.of(10, -61, 10, 16, -56, 16));
        r.facing(facing);
        return r;
    }

    @ParameterizedTest
    @EnumSource(value = BlockFace.class, names = {"NORTH", "EAST", "SOUTH", "WEST"})
    void localWorldRoundTrip(BlockFace facing) {
        Room r = room(facing);
        for (int x = -3; x <= 3; x++)
            for (int z = -3; z <= 3; z++) {
                BlockPos w = r.toWorld(x, 2, z);
                assertEquals(new BlockPos(x, 2, z), r.toLocal(w.x(), w.y(), w.z()));
            }
        for (int rot = 0; rot < 360; rot += 90) assertEquals(rot, r.toLocalRotation(r.toWorldRotation(rot)));
    }

    @Test
    void localForwardPointsToFacing() {
        BlockPos a = room(BlockFace.SOUTH).anchor();
        assertEquals(a.add(0, 0, 1), room(BlockFace.SOUTH).toWorld(0, 0, 1));
        assertEquals(a.add(1, 0, 0), room(BlockFace.EAST).toWorld(0, 0, 1));
        assertEquals(a.add(0, 0, -1), room(BlockFace.NORTH).toWorld(0, 0, 1));
        assertEquals(a.add(-1, 0, 0), room(BlockFace.WEST).toWorld(0, 0, 1));
    }

    @Test
    void layoutCarriesOverBetweenFacings() {
        // the same local placement ends up mirrored around the anchor in a north-facing room
        Room south = room(BlockFace.SOUTH), north = room(BlockFace.NORTH);
        BlockPos local = south.toLocal(13, -60, 14);
        BlockPos inNorth = north.toWorld(local.x(), local.y(), local.z());
        assertEquals(new BlockPos(13, -60, 12), inNorth);
        assertEquals(180, north.toWorldRotation(south.toLocalRotation(0)));
    }

    @Test
    void defaultNames() {
        Room r = room(BlockFace.SOUTH);
        assertEquals("Kamer 12", r.displayName());
        r.label("Penthouse");
        assertEquals("Penthouse", r.displayName());
        r.customName("Skibidi Suite");
        assertEquals("Skibidi Suite", r.displayName());
        assertEquals("Kamer lobby", new Room("lobby").defaultName());
    }

    @Test
    void doorsMatchBothHalves() {
        Room r = room(BlockFace.SOUTH);
        r.doors().add(new BlockPos(13, -60, 10));
        assertTrue(r.isDoor(new BlockPos(13, -60, 10)));
        assertTrue(r.isDoor(new BlockPos(13, -59, 10)));
        assertFalse(r.isDoor(new BlockPos(13, -58, 10)));
    }

    @Test
    void yamlRoundTrip() throws Exception {
        Room r = room(BlockFace.EAST);
        r.price(150);
        r.doors().add(new BlockPos(10, -60, 13));
        r.storageBlock(new BlockPos(15, -60, 15));
        r.renter(UUID.randomUUID());
        r.paidUntil(123456789L);
        r.label("Suite");
        r.warnStage(2);
        r.furniture().add(new PlacedFurniture("bed", "bed_basic", 1, 1, -2, 90));
        UUID friend = UUID.randomUUID();
        r.members().put(friend, EnumSet.of(RoomPerm.DOOR, RoomPerm.FURNISH));
        Room back = Room.fromYaml("kamer12", r.toYaml());
        assertEquals(r.bounds(), back.bounds());
        assertEquals(BlockFace.EAST, back.facing());
        assertEquals(r.doors(), back.doors());
        assertEquals(r.storageBlock(), back.storageBlock());
        assertEquals(r.renter(), back.renter());
        assertEquals(123456789L, back.paidUntil());
        assertEquals("Suite", back.label());
        assertEquals(2, back.warnStage());
        assertEquals(r.furniture(), back.furniture());
        assertEquals(150, back.price());
        assertNull(back.npcLocation());
        assertEquals(r.members(), back.members());
        assertTrue(back.hasAccess(friend));
        assertEquals(EnumSet.of(RoomPerm.DOOR, RoomPerm.FURNISH), back.perms(friend));
        assertTrue(back.hasAccess(r.renter()));
        assertFalse(back.hasAccess(UUID.randomUUID()));
    }

    @Test
    void permissions() {
        Room r = room(BlockFace.SOUTH);
        UUID owner = UUID.randomUUID(), guest = UUID.randomUUID(), admin = UUID.randomUUID();
        r.renter(owner);
        r.members().put(guest, EnumSet.of(RoomPerm.DOOR));
        r.members().put(admin, EnumSet.allOf(RoomPerm.class));
        for (RoomPerm p : RoomPerm.values()) assertTrue(r.can(owner, p), "renter can " + p);
        assertTrue(r.can(guest, RoomPerm.DOOR));
        assertFalse(r.can(guest, RoomPerm.STORAGE));
        assertFalse(r.can(guest, RoomPerm.MANAGE));
        assertTrue(r.can(admin, RoomPerm.MANAGE));
        assertFalse(r.can(UUID.randomUUID(), RoomPerm.DOOR));
        assertFalse(r.can(null, RoomPerm.DOOR));
    }

    @Test
    void legacyMembersGetDoorStorageInteract() throws Exception {
        UUID old = UUID.randomUUID();
        // v1.1 stored members as plain uuids
        String yaml = room(BlockFace.SOUTH).toYaml().replace("members: []", "members:\n- " + old);
        Room back = Room.fromYaml("kamer12", yaml);
        assertEquals(EnumSet.of(RoomPerm.DOOR, RoomPerm.STORAGE, RoomPerm.INTERACT), back.perms(old));
    }

    @Test
    void permParsing() {
        assertEquals(EnumSet.of(RoomPerm.DOOR, RoomPerm.MANAGE), RoomPerm.parse("door, MANAGE,onzin"));
        assertEquals(EnumSet.noneOf(RoomPerm.class), RoomPerm.parse(""));
        EnumSet<RoomPerm> all = EnumSet.allOf(RoomPerm.class);
        assertEquals(all, RoomPerm.parse(RoomPerm.serialize(all)));
    }

    @Test
    void resetClearsRental() {
        Room r = room(BlockFace.SOUTH);
        r.renter(UUID.randomUUID());
        r.customName("x");
        r.warnStage(3);
        r.furniture().add(new PlacedFurniture("bed", "b", 0, 0, 0, 0));
        r.members().put(UUID.randomUUID(), EnumSet.of(RoomPerm.DOOR));
        r.resetRental();
        assertTrue(r.members().isEmpty());
        assertFalse(r.isRented());
        assertNull(r.customName());
        assertEquals(0, r.warnStage());
        assertTrue(r.furniture().isEmpty());
    }
}
