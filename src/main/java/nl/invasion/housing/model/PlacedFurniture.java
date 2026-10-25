package nl.invasion.housing.model;

/**
 * A furniture piece placed in a room, stored in room-local coordinates (see {@link Room#toWorld})
 * so the same layout can be re-used in a different room.
 *
 * @param rotation local rotation in degrees (0/90/180/270, clockwise seen from above)
 */
public record PlacedFurniture(String category, String variantId, int lx, int ly, int lz, int rotation) {

    public String serialize() {
        return category + ";" + variantId + ";" + lx + ";" + ly + ";" + lz + ";" + rotation;
    }

    public static PlacedFurniture parse(String s) {
        String[] p = s.split(";");
        if (p.length < 6) return null;
        try {
            return new PlacedFurniture(p[0], p[1], Integer.parseInt(p[2]), Integer.parseInt(p[3]),
                    Integer.parseInt(p[4]), Integer.parseInt(p[5]));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
