package nl.invasion.housing.model;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZoneTest {

    @Test
    void floorAreaAndLimits() {
        Box room = Box.of(10, -61, 10, 16, -56, 16); // 7 x 7
        assertEquals(49, Zone.floorArea(room));
        Zone z = new Zone("Penthouse");
        assertEquals("penthouse", z.id);
        assertTrue(z.fitsArea(49));
        z.minFloorArea = 60;
        assertFalse(z.fitsArea(49));
        assertTrue(z.fitsArea(60));
        z.minFloorArea = 0;
        z.maxFloorArea = 40;
        assertFalse(z.fitsArea(49));
    }

    @Test
    void furnitureRules() {
        Zone z = new Zone("buitenwijk");
        assertTrue(z.allowsCategory("bed"));
        assertTrue(z.allowsTier(99));
        z.maxFurnitureTier = 1;
        z.categories = List.of("bed", "lamp");
        assertTrue(z.allowsTier(1));
        assertFalse(z.allowsTier(2));
        assertTrue(z.allowsCategory("BED"));
        assertFalse(z.allowsCategory("keuken"));
    }

    @Test
    void setFromCommand() {
        Zone z = new Zone("x");
        assertNull(z.set("price-multiplier", "2,5"));
        assertEquals(2.5, z.priceMultiplier);
        assertNull(z.set("door-anti-break", "false"));
        assertEquals(Boolean.FALSE, z.doorAntiBreak);
        assertNull(z.set("door-anti-break", "upgrade"));
        assertNull(z.doorAntiBreak);
        assertNull(z.set("categories", "bed, lamp"));
        assertEquals(List.of("bed", "lamp"), z.categories);
        assertNull(z.set("categories", "all"));
        assertTrue(z.categories.isEmpty());
        assertNull(z.set("refund-percent", "150"));
        assertEquals(100, z.refundPercent);
        // (icon needs a running server for Material lookups; covered by the e2e tests)
        assertNotNull(z.set("bonus-slots", "veel"));
        assertNotNull(z.set("bestaat-niet", "1"));
    }

    @Test
    void yamlRoundTrip() {
        Zone z = new Zone("penthouse");
        z.display = "<gold>Penthouse";
        z.permission = "invasionhousing.zone.penthouse";
        z.priceMultiplier = 2.5;
        z.minFloorArea = 60;
        z.bonusSlots = 4;
        z.bonusStoragePages = 1;
        z.maxMembers = 10;
        z.doorAntiBreak = true;
        z.roomNpc = false;
        z.refundPercent = 50;
        z.lightLevel = 10;
        z.categories = List.of("bed");
        YamlConfiguration y = new YamlConfiguration();
        y.createSection("z", z.toMap());
        Zone back = Zone.load("penthouse", y.getConfigurationSection("z"));
        assertEquals(z.toMap(), back.toMap());

        // "upgrade" means: no forced door behaviour
        y.set("z.door-anti-break", "upgrade");
        assertNull(Zone.load("penthouse", y.getConfigurationSection("z")).doorAntiBreak);
    }
}
