package nl.invasion.housing.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import nl.invasion.housing.config.Messages;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class Items {

    private Items() { }

    public static ItemStack of(Material m, Component name, List<Component> lore) {
        ItemStack i = new ItemStack(m == null || !m.isItem() ? Material.PAPER : m);
        ItemMeta meta = i.getItemMeta();
        meta.displayName(name.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        List<Component> l = new ArrayList<>();
        for (Component c : lore) l.add(c.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        meta.lore(l);
        meta.addItemFlags(ItemFlag.values());
        i.setItemMeta(meta);
        return i;
    }

    public static ItemStack of(Material m, String nameMm, List<String> loreMm, Object... placeholders) {
        List<Component> lore = new ArrayList<>();
        for (String s : loreMm) lore.add(Messages.parse(s, placeholders));
        return of(m, Messages.parse(nameMm, placeholders), lore);
    }

    public static ItemStack glow(ItemStack i) {
        ItemMeta meta = i.getItemMeta();
        meta.setEnchantmentGlintOverride(true);
        i.setItemMeta(meta);
        return i;
    }

    public static ItemStack filler() {
        return of(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), List.of());
    }
}
