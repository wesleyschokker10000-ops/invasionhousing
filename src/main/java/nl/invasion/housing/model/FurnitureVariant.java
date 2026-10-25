package nl.invasion.housing.model;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

/** A furniture piece in the catalog (furniture.yml). */
public final class FurnitureVariant {

    public final String id;
    public String category;
    public String display;
    public String schematic;
    public double price;
    public int tier;
    public Material icon;
    public String permission;
    public boolean buyable;
    public List<String> lore = new ArrayList<>();

    public FurnitureVariant(String id) {
        this.id = id;
    }

    public boolean isFree() {
        return price <= 0 && buyable && (permission == null || permission.isEmpty());
    }
}
