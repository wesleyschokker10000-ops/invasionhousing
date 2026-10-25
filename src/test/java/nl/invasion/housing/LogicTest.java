package nl.invasion.housing;

import nl.invasion.housing.config.Settings;
import nl.invasion.housing.model.Box;
import nl.invasion.housing.model.PlacedFurniture;
import nl.invasion.housing.service.RentService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogicTest {

    private static final long DAY = 86_400_000L;

    @Test
    void refundIsProRata() {
        long now = 1_000_000_000L;
        // used 2 of 7 days -> 5 days back
        assertEquals(500.0 * 5 / 7, RentService.refund(500, now + 5 * DAY, now, 7 * DAY), 0.01);
        // unused week back in full, prepaid extra week counts too
        assertEquals(100.0, RentService.refund(100, now + 7 * DAY, now, 7 * DAY));
        assertEquals(200.0, RentService.refund(100, now + 14 * DAY, now, 7 * DAY));
        // expired -> nothing
        assertEquals(0.0, RentService.refund(100, now - 1, now, 7 * DAY));
        // rounded down to cents
        assertEquals(33.33, RentService.refund(100, now + DAY, now, 3 * DAY));
    }

    @Test
    void durations() {
        assertEquals(2 * DAY, Settings.parseDuration("2d"));
        assertEquals(3_600_000L, Settings.parseDuration("1h"));
        assertEquals(3_600_000L, Settings.parseDuration("1u"));
        assertEquals(30 * 60_000L, Settings.parseDuration("30m"));
        assertEquals(DAY / 2, Settings.parseDuration("0.5d"));
        assertEquals(0, Settings.parseDuration("abc"));
        assertEquals(0, Settings.parseDuration(null));
    }

    @Test
    void boxes() {
        Box a = Box.of(16, 0, 16, 10, 5, 10);
        assertEquals(10, a.minX());
        assertTrue(a.contains(10, 0, 16));
        assertFalse(a.contains(17, 0, 16));
        assertTrue(a.containsPoint(16.9, 5.9, 16.9));
        assertFalse(a.containsPoint(17.0, 0, 10));
        assertTrue(a.intersects(Box.of(16, 5, 16, 20, 9, 20)));
        assertFalse(a.intersects(Box.of(17, 0, 10, 20, 5, 16)));
        assertTrue(a.contains(Box.of(11, 1, 11, 15, 4, 15)));
        assertEquals(7 * 6 * 7, a.volume());
    }

    @Test
    void placedFurnitureSerialization() {
        PlacedFurniture f = new PlacedFurniture("bed", "bed_luxe", -2, 1, 3, 270);
        assertEquals(f, PlacedFurniture.parse(f.serialize()));
        assertNull(PlacedFurniture.parse("kapot"));
        assertNull(PlacedFurniture.parse("a;b;c;d;e;f"));
    }
}
