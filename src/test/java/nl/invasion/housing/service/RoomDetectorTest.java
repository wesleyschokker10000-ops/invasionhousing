package nl.invasion.housing.service;

import nl.invasion.housing.model.BlockPos;
import nl.invasion.housing.model.Box;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RoomDetectorTest {

    private static final Box ROOM = Box.of(10, -61, 10, 16, -56, 16);

    @Test
    void inwardDirectionFromDoorPosition() {
        assertEquals(BlockFace.SOUTH, RoomDetector.inward(ROOM, new BlockPos(13, -60, 10)));
        assertEquals(BlockFace.NORTH, RoomDetector.inward(ROOM, new BlockPos(13, -60, 16)));
        assertEquals(BlockFace.EAST, RoomDetector.inward(ROOM, new BlockPos(10, -60, 13)));
        assertEquals(BlockFace.WEST, RoomDetector.inward(ROOM, new BlockPos(16, -60, 13)));
        // door just outside the selection
        assertEquals(BlockFace.SOUTH, RoomDetector.inward(ROOM, new BlockPos(13, -60, 9)));
        assertNull(RoomDetector.inward(ROOM, new BlockPos(13, -60, 13)));
    }
}
