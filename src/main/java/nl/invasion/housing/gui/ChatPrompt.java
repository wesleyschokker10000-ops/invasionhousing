package nl.invasion.housing.gui;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import nl.invasion.housing.InvasionHousing;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Captures the next chat line of a player (e.g. for naming a room). */
public final class ChatPrompt implements Listener {

    private record Pending(Consumer<String> handler, long expires) {}

    private final InvasionHousing plugin;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    public ChatPrompt(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    public void ask(Player p, Consumer<String> handler) {
        pending.put(p.getUniqueId(), new Pending(handler, System.currentTimeMillis() + 60_000));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Pending p = pending.remove(event.getPlayer().getUniqueId());
        if (p == null || p.expires() < System.currentTimeMillis()) return;
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.equalsIgnoreCase("annuleer") || text.equalsIgnoreCase("cancel")) {
                plugin.messages().send(event.getPlayer(), "prompt.cancelled");
                return;
            }
            p.handler().accept(text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }
}
