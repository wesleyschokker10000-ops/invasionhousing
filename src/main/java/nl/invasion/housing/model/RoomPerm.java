package nl.invasion.housing.model;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** What a room member is allowed to do. The renter can always do everything. */
public enum RoomPerm {
    /** Open the door. */
    DOOR,
    /** Use the safe. */
    STORAGE,
    /** Use beds, buttons, levers etc. inside the room. */
    INTERACT,
    /** Place, move and remove furniture (only pieces the renter owns). */
    FURNISH,
    /** Add/edit members (not other managers), rename the room, extend the rent. */
    MANAGE;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static RoomPerm byKey(String key) {
        for (RoomPerm p : values()) if (p.key().equalsIgnoreCase(key.trim())) return p;
        return null;
    }

    public static String serialize(Set<RoomPerm> perms) {
        StringBuilder sb = new StringBuilder();
        for (RoomPerm p : perms) {
            if (sb.length() > 0) sb.append(',');
            sb.append(p.key());
        }
        return sb.toString();
    }

    public static EnumSet<RoomPerm> parse(String s) {
        EnumSet<RoomPerm> out = EnumSet.noneOf(RoomPerm.class);
        if (s == null || s.isBlank()) return out;
        for (String part : s.split(",")) {
            RoomPerm p = byKey(part);
            if (p != null) out.add(p);
        }
        return out;
    }
}
