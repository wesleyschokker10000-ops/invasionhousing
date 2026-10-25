package nl.invasion.housing.config;

public enum UpgradeType {
    STORAGE_ROWS("kluis"),
    STORAGE_PAGES("extra-kisten"),
    DOOR("deur"),
    SLOTS("slots"),
    LIGHT("licht"),
    ATMOSPHERE("sfeer");

    public final String key;

    UpgradeType(String key) {
        this.key = key;
    }

    public static UpgradeType byKey(String key) {
        for (UpgradeType t : values()) if (t.key.equalsIgnoreCase(key)) return t;
        return null;
    }
}
