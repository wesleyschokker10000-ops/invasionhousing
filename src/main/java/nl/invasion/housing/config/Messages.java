package nl.invasion.housing.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * messages.yml wrapper. Placeholders are passed as key/value pairs: {@code send(p, "rent.ok", "room", name)}.
 * Values are inserted unparsed, except keys ending in "_mm" which are parsed as MiniMessage.
 */
public final class Messages {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final YamlConfiguration messages;
    private final YamlConfiguration defaults;

    public Messages(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) plugin.saveResource("messages.yml", false);
        messages = YamlConfiguration.loadConfiguration(file);
        var res = plugin.getResource("messages.yml");
        defaults = res == null ? new YamlConfiguration()
                : YamlConfiguration.loadConfiguration(new InputStreamReader(res, StandardCharsets.UTF_8));
    }

    public String raw(String key) {
        String s = messages.getString(key);
        if (s == null) s = defaults.getString(key, "<red>Missende tekst: " + key);
        return s;
    }

    public List<String> rawList(String key) {
        List<String> l = messages.getStringList(key);
        if (l.isEmpty()) l = defaults.getStringList(key);
        return l;
    }

    public Component get(String key, Object... placeholders) {
        return parse(raw(key), placeholders);
    }

    public List<Component> list(String key, Object... placeholders) {
        List<Component> out = new ArrayList<>();
        for (String line : rawList(key)) out.add(parse(line, placeholders));
        return out;
    }

    public void send(CommandSender to, String key, Object... placeholders) {
        String raw = raw(key);
        if (raw.isEmpty()) return;
        to.sendMessage(parse(raw("prefix") + raw, placeholders));
    }

    public void actionBar(Player to, String key, Object... placeholders) {
        to.sendActionBar(get(key, placeholders));
    }

    public static Component parse(String text, Object... placeholders) {
        return MM.deserialize(text, resolver(placeholders));
    }

    public static TagResolver resolver(Object... placeholders) {
        TagResolver.Builder b = TagResolver.builder();
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            String k = String.valueOf(placeholders[i]);
            Object v = placeholders[i + 1];
            if (v instanceof Component c) b.resolver(Placeholder.component(k, c));
            else if (k.endsWith("_mm")) b.resolver(Placeholder.parsed(k, String.valueOf(v)));
            else b.resolver(Placeholder.unparsed(k, String.valueOf(v)));
        }
        return b.build();
    }
}
