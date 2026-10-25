package nl.invasion.housing.command;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.gui.AtmosphereMenu;
import nl.invasion.housing.gui.FurnitureMenu;
import nl.invasion.housing.gui.MainMenu;
import nl.invasion.housing.gui.MembersMenu;
import nl.invasion.housing.gui.ReceptionMenu;
import nl.invasion.housing.gui.UpgradeMenu;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class RoomCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("info", "huren", "verlengen", "opgeven", "naam", "inrichten",
            "kluis", "upgrades", "sfeer", "leden", "toevoegen", "verwijderen", "rol", "annuleer", "receptie", "help");

    private final InvasionHousing plugin;

    public RoomCommand(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        var m = plugin.messages();
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Alleen voor spelers.");
            return true;
        }
        // own room, or a room the player is a member of
        Room room = plugin.actions().roomFor(p);
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "" -> {
                if (room != null) new MainMenu(plugin, p, room).open();
                else m.send(p, "no-room-hint");
            }
            case "help" -> m.list("help").forEach(p::sendMessage);
            case "info" -> {
                if (room == null) {
                    m.send(p, "no-room-hint");
                    return true;
                }
                m.send(p, "info", "room", room.displayName(), "id", room.id(),
                        "until", Text.date(room.paidUntil()),
                        "left", Text.duration(room.paidUntil() - System.currentTimeMillis()),
                        "price", plugin.economy().format(plugin.zones().price(room)), "days", plugin.settings().periodDays,
                        "zone_mm", plugin.zones().of(room).display);
            }
            case "huren" -> {
                if (!plugin.settings().allowCommandRent && !p.hasPermission("invasionhousing.bypass")) {
                    m.send(p, "rent.use-door");
                    return true;
                }
                Room target = args.length > 1 ? plugin.rooms().get(args[1]) : null;
                if (target == null) {
                    m.send(p, "unknown-room");
                    return true;
                }
                plugin.actions().confirmRent(p, target);
            }
            case "verlengen" -> plugin.rent().extend(p, room);
            case "opgeven" -> plugin.actions().confirmLeave(p);
            case "naam" -> {
                if (args.length < 2) plugin.actions().askRename(p, room);
                else plugin.actions().rename(p, room, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            }
            case "annuleer" -> plugin.placement().cancel(p, true);
            case "toevoegen" -> {
                if (args.length < 2) plugin.actions().askAddMember(p, room);
                else plugin.actions().addMember(p, room, args[1], args.length > 2 ? args[2] : null);
            }
            case "verwijderen", "rol" -> {
                if (room == null) {
                    m.send(p, "no-room");
                    return true;
                }
                if (args.length < (sub.equals("rol") ? 3 : 2)) {
                    if (sub.equals("rol")) m.send(p, "members.role-usage", "roles", String.join(", ", plugin.settings().roles.keySet()));
                    else new MembersMenu(plugin, p, room).open();
                    return true;
                }
                UUID member = plugin.actions().memberByName(room, args[1]);
                if (member == null) m.send(p, "members.not-member", "player", args[1]);
                else if (sub.equals("rol")) plugin.actions().setRole(p, room, member, args[2]);
                else plugin.actions().removeMember(p, room, member);
            }
            case "leden" -> {
                if (room == null) {
                    m.send(p, "no-room-hint");
                    return true;
                }
                new MembersMenu(plugin, p, room).open();
            }
            case "receptie" -> {
                if (!plugin.settings().receptionCommandAccess && !p.hasPermission("invasionhousing.bypass")) {
                    m.send(p, "reception.go-to-npc");
                    return true;
                }
                new ReceptionMenu(plugin, p).open();
            }
            case "inrichten", "kluis", "upgrades", "sfeer" -> {
                if (room == null) {
                    m.send(p, "no-room-hint");
                    return true;
                }
                switch (sub) {
                    case "inrichten" -> new FurnitureMenu(plugin, p, room).open();
                    case "kluis" -> plugin.actions().openStorage(p, room, 0);
                    case "upgrades" -> new UpgradeMenu(plugin, p, room).open();
                    default -> new AtmosphereMenu(plugin, p, room).open();
                }
            }
            default -> m.list("help").forEach(p::sendMessage);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        Room room = sender instanceof Player p ? plugin.actions().roomFor(p) : null;
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            options.addAll(SUBS);
        } else if (args.length == 2 && sub.equals("toevoegen")) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online != sender && (room == null || !room.isMember(online.getUniqueId()))) options.add(online.getName());
            }
        } else if (args.length == 2 && (sub.equals("verwijderen") || sub.equals("rol")) && room != null) {
            for (UUID u : room.members().keySet()) options.add(plugin.actions().nameOf(u));
        } else if (args.length == 3 && (sub.equals("toevoegen") || sub.equals("rol"))) {
            options.addAll(plugin.settings().roles.keySet());
        } else if (args.length == 2 && sub.equals("huren")) {
            for (Room r : plugin.rooms().all()) if (!r.isRented()) options.add(r.id());
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) if (o != null && o.toLowerCase(Locale.ROOT).startsWith(last)) out.add(o);
        return out;
    }
}
