package nl.invasion.housing.command;

import com.sk89q.worldedit.EmptyClipboardException;
import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.config.Messages;
import nl.invasion.housing.config.UpgradeType;
import nl.invasion.housing.gui.ReceptionMenu;
import nl.invasion.housing.model.BlockPos;
import nl.invasion.housing.model.Box;
import nl.invasion.housing.model.Category;
import nl.invasion.housing.model.FurnitureVariant;
import nl.invasion.housing.model.Parcel;
import nl.invasion.housing.model.PlacedFurniture;
import nl.invasion.housing.model.PlayerData;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.model.Zone;
import nl.invasion.housing.service.RentService;
import nl.invasion.housing.service.RoomDetector;
import nl.invasion.housing.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Openable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class AdminCommand implements CommandExecutor, TabCompleter {

    private final InvasionHousing plugin;

    public AdminCommand(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    private static void msg(CommandSender s, String mm) {
        s.sendMessage(Messages.parse("<dark_aqua>[IH]</dark_aqua> " + mm));
    }

    private static String join(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, Math.min(from, args.length), args.length));
    }

    private static Double num(String s) {
        try {
            return Double.parseDouble(s.replace(",", "."));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("invasionhousing.admin")) {
            msg(sender, "<red>Geen permissie.");
            return true;
        }
        if (args.length == 0) {
            help(sender);
            return true;
        }
        try {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "reload" -> {
                    plugin.reload();
                    msg(sender, "<green>Config, berichten en meubel-catalogus herladen.");
                }
                case "config" -> config(sender, args);
                case "room" -> room(sender, args);
                case "furniture" -> furniture(sender, args);
                case "category" -> category(sender, args);
                case "player" -> player(sender, args);
                case "reception" -> reception(sender, args);
                case "zone" -> zone(sender, args);
                case "tick" -> {
                    plugin.rent().tick();
                    msg(sender, "<green>Huurcontrole uitgevoerd.");
                }
                default -> help(sender);
            }
        } catch (UsageException e) {
            msg(sender, "<red>Gebruik: <white>" + e.getMessage());
        }
        return true;
    }

    private static final class UsageException extends RuntimeException {
        UsageException(String usage) {
            super(usage);
        }
    }

    private static void need(String[] args, int n, String usage) {
        if (args.length < n) throw new UsageException(usage);
    }

    private void help(CommandSender s) {
        String[] lines = {
                "<gold><bold>InvasionHousing admin",
                "<yellow>/ih reload <gray>- herlaad config, berichten en meubels",
                "<yellow>/ih config get|set <pad> [waarde] <gray>- config.yml aanpassen",
                "<yellow>/ih room create <id> <prijs> <gray>- kamer van je WE selectie (deur/kluis/NPC automatisch)",
                "<yellow>/ih room bulk <prefix> <startprijs> <stap> <gray>- alle kamers in een WE selectie",
                "<yellow>/ih room clone <bron> <nieuw-id> | setlabel <id> <naam>",
                "<yellow>/ih room setdoor|setstorage <id> <gray>- kijk naar deur/blok",
                "<yellow>/ih room setnpc|setexit <id> [remove] <gray>- je huidige positie",
                "<yellow>/ih room setprice <id> <prijs> | setfacing <id> <richting>",
                "<yellow>/ih room snapshot|rebuild|info|tp|delete <id>",
                "<yellow>/ih room evict <id> [refund] | setrenter <id> <speler> [dagen] | addtime <id> <dagen>",
                "<yellow>/ih room list",
                "<yellow>/ih furniture create <id> <categorie> <prijs> [tier] <gray>- van je //copy",
                "<yellow>/ih furniture import <id> <categorie> <prijs> <bestand.schem>",
                "<yellow>/ih furniture set <id> <display|price|tier|icon|category|permission|buyable|schematic|lore> <waarde>",
                "<yellow>/ih furniture delete <id> | list [categorie]",
                "<yellow>/ih category add <id> <icon> <naam> | remove <id> | list",
                "<yellow>/ih player info|unlock|lock|upgrade|resetlayout <speler> ...",
                "<yellow>/ih reception create|delete <id> | list | parcels <speler> | open",
                "<yellow>/ih zone list | info|create|delete <zone> | set <zone> <eigenschap> <waarde> | default <zone>",
                "<yellow>/ih room setzone <id|prefix*> <zone> [force] <gray>- bv. vleugelb* penthouse",
                "<yellow>/ih tick <gray>- forceer huurcontrole",
        };
        for (String l : lines) s.sendMessage(Messages.parse(l));
    }

    // ------------------------------------------------------------------ config

    private void config(CommandSender s, String[] args) {
        need(args, 3, "/ih config get|set <pad> [waarde]");
        String path = args[2];
        if (args[1].equalsIgnoreCase("get")) {
            Object v = plugin.getConfig().get(path);
            msg(s, "<yellow>" + Text.escape(path) + "</yellow> = <white>" + Text.escape(String.valueOf(v)));
            return;
        }
        need(args, 4, "/ih config set <pad> <waarde>");
        String raw = join(args, 3);
        Object value = raw;
        if (raw.equalsIgnoreCase("true") || raw.equalsIgnoreCase("false")) value = Boolean.parseBoolean(raw);
        else if (raw.matches("-?\\d+")) value = Long.parseLong(raw);
        else if (raw.matches("-?\\d+[.,]\\d+")) value = Double.parseDouble(raw.replace(",", "."));
        if (!plugin.getConfig().contains(path)) msg(s, "<gold>Let op: pad bestond nog niet, wordt aangemaakt.");
        plugin.getConfig().set(path, value);
        plugin.saveConfig();
        plugin.reload();
        msg(s, "<green>" + Text.escape(path) + " = " + Text.escape(String.valueOf(value)) + " (herladen)");
    }

    // ------------------------------------------------------------------ rooms

    private Room requireRoom(String[] args, int idx, String usage) {
        need(args, idx + 1, usage);
        Room r = plugin.rooms().get(args[idx]);
        if (r == null) throw new UsageException(usage + "  <red>(onbekende kamer " + Text.escape(args[idx]) + ")");
        return r;
    }

    private Player requirePlayer(CommandSender s) {
        if (s instanceof Player p) return p;
        throw new UsageException("dit commando moet in-game");
    }

    private void room(CommandSender s, String[] args) {
        need(args, 2, "/ih room <create|bulk|clone|setlabel|setzone|delete|list|info|setdoor|setstorage|setnpc|setexit|setprice|setfacing|snapshot|rebuild|evict|setrenter|addtime|tp>");
        String sub = args[1].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "create", "clone" -> {
                boolean clone = sub.equals("clone");
                String usage = clone ? "/ih room clone <bron> <nieuw-id>" : "/ih room create <id> <prijs>";
                need(args, 4, usage);
                Player p = requirePlayer(s);
                Room source = clone ? requireRoom(args, 2, usage) : null;
                String id = (clone ? args[3] : args[2]).toLowerCase(Locale.ROOT);
                Double price = clone ? Double.valueOf(source.price()) : num(args[3]);
                if (price == null || price < 0) throw new UsageException(usage);
                Box sel = plugin.schematics().selection(p);
                if (sel == null) {
                    msg(s, "<red>Maak eerst een WorldEdit selectie (//wand) van de hele kamer, muren inbegrepen.");
                    return;
                }
                Room r = createRoom(s, id, p.getWorld(), sel, price, p);
                if (r == null) return;
                if (clone && source.label() != null) {
                    r.label(source.label());
                    plugin.rooms().save(r);
                }
                msg(s, "<gray>Klopt iets niet? Overschrijf met <yellow>/ih room setdoor|setstorage|setnpc|setexit|setfacing " + id + "</yellow>.");
            }
            case "bulk" -> {
                need(args, 5, "/ih room bulk <prefix> <startprijs> <stap> [max-volume]");
                Player p = requirePlayer(s);
                String prefix = args[2].toLowerCase(Locale.ROOT);
                Double start = num(args[3]), step = num(args[4]);
                if (start == null || step == null || !prefix.matches("[a-z0-9_-]{1,24}"))
                    throw new UsageException("/ih room bulk <prefix> <startprijs> <stap> [max-volume]");
                int maxVolume = args.length > 5 && num(args[5]) != null ? num(args[5]).intValue() : 2000;
                Box sel = plugin.schematics().selection(p);
                if (sel == null) {
                    msg(s, "<red>Selecteer eerst met WorldEdit de hele vleugel/verdieping (gangen en kamers).");
                    return;
                }
                if ((long) sel.volume() > 2_000_000L) {
                    msg(s, "<red>Selectie is te groot (max 2 miljoen blokken).");
                    return;
                }
                List<RoomDetector.Found> found = RoomDetector.scan(p.getWorld(), sel, maxVolume);
                int n = 1, created = 0, skipped = 0;
                for (RoomDetector.Found f : found) {
                    boolean exists = false;
                    for (Room other : plugin.rooms().all())
                        if (other.world().equals(p.getWorld().getName()) && other.bounds().intersects(f.bounds())) exists = true;
                    if (exists) {
                        skipped++;
                        continue;
                    }
                    while (plugin.rooms().get(prefix + n) != null) n++;
                    Room r = createRoom(s, prefix + n, p.getWorld(), f.bounds(), start + step * created, null);
                    if (r != null) created++;
                    n++;
                }
                msg(s, "<gold>Bulk klaar: <white>" + created + "</white> kamers aangemaakt, " + skipped
                        + " overgeslagen (bestond al), " + found.size() + " deuren met een afgesloten ruimte gevonden.");
            }
            case "setlabel" -> {
                Room r = requireRoom(args, 2, "/ih room setlabel <id> <naam|none>");
                need(args, 4, "/ih room setlabel <id> <naam|none>");
                String label = join(args, 3);
                r.label(label.equalsIgnoreCase("none") ? null : Text.clean(label));
                plugin.rooms().save(r);
                msg(s, "<green>Standaardnaam van " + r.id() + " is nu <white>" + Text.escape(r.defaultName()));
            }
            case "delete" -> {
                Room r = requireRoom(args, 2, "/ih room delete <id>");
                if (r.isRented()) plugin.rent().end(r, RentService.EndReason.DELETED);
                plugin.rooms().delete(r);
                msg(s, "<green>Kamer " + r.id() + " verwijderd.");
            }
            case "list" -> {
                msg(s, "<gold>Kamers (" + plugin.rooms().all().size() + "):");
                for (Room r : plugin.rooms().all()) {
                    String who = r.isRented() ? "<red>" + nameOf(r) + "</red> tot " + Text.date(r.paidUntil()) : "<green>vrij</green>";
                    s.sendMessage(Messages.parse("<gray>- <white>" + r.id() + "</white> [" + plugin.zones().of(r).id + "] "
                            + plugin.economy().format(plugin.zones().price(r))
                            + " | " + who + " <dark_gray>(" + r.world() + ")"));
                }
            }
            case "info" -> {
                Room r = requireRoom(args, 2, "/ih room info <id>");
                Box b = r.bounds();
                msg(s, "<gold>Kamer " + r.id() + " <gray>(" + Text.escape(r.displayName()) + ")");
                s.sendMessage(Messages.parse("<gray>Wereld: <white>" + r.world() + "</white> bounds: <white>" + b.minX() + "," + b.minY() + "," + b.minZ()
                        + " -> " + b.maxX() + "," + b.maxY() + "," + b.maxZ() + "</white> richting: <white>" + r.facing()));
                s.sendMessage(Messages.parse("<gray>Zone: <white>" + plugin.zones().of(r).id + "</white> ("
                        + Zone.floorArea(r.bounds()) + " m², " + (plugin.zones().of(r).fitsArea(Zone.floorArea(r.bounds())) ? "<green>past" : "<red>past niet") + "<gray>)"));
                s.sendMessage(Messages.parse("<gray>Prijs: <white>" + plugin.economy().format(r.price()) + " → "
                        + plugin.economy().format(plugin.zones().price(r)) + "</white> deuren: <white>" + r.doors().size()
                        + "</white> kluis: <white>" + (r.storageBlock() == null ? "-" : r.storageBlock()) + "</white> npc: <white>"
                        + (r.npcLocation() == null ? "-" : "ja") + "</white> exit: <white>" + (r.exitLocation() == null ? "-" : "ja")));
                s.sendMessage(Messages.parse("<gray>Snapshot: " + (plugin.schematics().snapshotFile(r.id()).exists() ? "<green>ja" : "<red>NEE")));
                if (r.isRented()) {
                    s.sendMessage(Messages.parse("<gray>Huurder: <white>" + nameOf(r) + "</white> sinds " + Text.date(r.rentedSince())
                            + " tot <white>" + Text.date(r.paidUntil()) + "</white> meubels: <white>" + r.furniture().size()));
                    List<String> names = new ArrayList<>();
                    for (var e : r.members().entrySet()) {
                        String n = Bukkit.getOfflinePlayer(e.getKey()).getName();
                        names.add((n == null ? e.getKey().toString() : n) + " (" + nl.invasion.housing.model.RoomPerm.serialize(e.getValue()) + ")");
                    }
                    s.sendMessage(Messages.parse("<gray>Leden: <white>" + (names.isEmpty() ? "-" : Text.escape(String.join(", ", names)))));
                }
            }
            case "setdoor" -> {
                Room r = requireRoom(args, 2, "/ih room setdoor <id>  (kijk naar de deur)");
                Player p = requirePlayer(s);
                Block b = p.getTargetBlockExact(6);
                if (b == null || !(b.getBlockData() instanceof Openable)) {
                    msg(s, "<red>Kijk naar een deur, valluik of hek.");
                    return;
                }
                if (b.getBlockData() instanceof Bisected bi && bi.getHalf() == Bisected.Half.TOP) b = b.getRelative(BlockFace.DOWN);
                BlockPos pos = BlockPos.of(b);
                if (r.doors().remove(pos)) msg(s, "<yellow>Deur verwijderd van kamer " + r.id() + ".");
                else {
                    r.doors().add(pos);
                    msg(s, "<green>Deur toegevoegd aan kamer " + r.id() + " (" + pos + "). Tip: ijzeren deuren werken het best.");
                }
                plugin.rooms().save(r);
            }
            case "setstorage" -> {
                Room r = requireRoom(args, 2, "/ih room setstorage <id>  (kijk naar het blok)");
                Player p = requirePlayer(s);
                Block b = p.getTargetBlockExact(6);
                if (b == null || b.getType().isAir()) {
                    msg(s, "<red>Kijk naar het kluis-blok (bv. een kist of vat).");
                    return;
                }
                r.storageBlock(BlockPos.of(b));
                plugin.rooms().save(r);
                msg(s, "<green>Kluis van kamer " + r.id() + " is nu " + b.getType().name().toLowerCase(Locale.ROOT) + " op " + BlockPos.of(b) + ".");
            }
            case "setnpc", "setexit" -> {
                Room r = requireRoom(args, 2, "/ih room " + sub + " <id> [remove]");
                boolean remove = args.length > 3 && args[3].equalsIgnoreCase("remove");
                Location loc = remove ? null : requirePlayer(s).getLocation();
                if (sub.equals("setnpc")) {
                    if (loc != null && !r.contains(loc)) {
                        msg(s, "<red>De NPC moet binnen de kamer staan.");
                        return;
                    }
                    plugin.npcs().removeRoomNpc(r);
                    r.npcLocation(loc);
                } else r.exitLocation(loc);
                plugin.rooms().save(r);
                msg(s, "<green>" + (sub.equals("setnpc") ? "NPC-plek" : "Exit") + " van kamer " + r.id() + (remove ? " verwijderd." : " ingesteld."));
            }
            case "setprice" -> {
                Room r = requireRoom(args, 2, "/ih room setprice <id> <prijs>");
                need(args, 4, "/ih room setprice <id> <prijs>");
                Double price = num(args[3]);
                if (price == null || price < 0) throw new UsageException("/ih room setprice <id> <prijs>");
                r.price(price);
                plugin.rooms().save(r);
                msg(s, "<green>Prijs van " + r.id() + " is nu " + plugin.economy().format(price) + " per " + plugin.settings().periodDays + " dagen.");
            }
            case "setfacing" -> {
                Room r = requireRoom(args, 2, "/ih room setfacing <id> <north|east|south|west>");
                need(args, 4, "/ih room setfacing <id> <north|east|south|west>");
                BlockFace f;
                try {
                    f = BlockFace.valueOf(args[3].toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    throw new UsageException("/ih room setfacing <id> <north|east|south|west>");
                }
                if (!f.isCartesian() || f == BlockFace.UP || f == BlockFace.DOWN) throw new UsageException("/ih room setfacing <id> <north|east|south|west>");
                if (r.isRented()) {
                    msg(s, "<red>Kan alleen als de kamer vrij is.");
                    return;
                }
                r.facing(f);
                plugin.rooms().save(r);
                msg(s, "<green>Richting van " + r.id() + " is nu " + f.name().toLowerCase(Locale.ROOT) + ".");
            }
            case "snapshot" -> {
                Room r = requireRoom(args, 2, "/ih room snapshot <id> [force]");
                boolean force = args.length > 3 && args[3].equalsIgnoreCase("force");
                if (r.isRented() && !force) {
                    msg(s, "<red>Kamer is verhuurd; de snapshot zou de meubels van de huurder bevatten. Gebruik 'force' om toch te gaan.");
                    return;
                }
                World w = r.bukkitWorld();
                if (w == null) {
                    msg(s, "<red>Wereld niet geladen.");
                    return;
                }
                try {
                    plugin.schematics().takeSnapshot(r.id(), w, r.bounds());
                    msg(s, "<green>Nieuwe standaard-snapshot opgeslagen voor " + r.id() + ".");
                } catch (Exception e) {
                    msg(s, "<red>Mislukt: " + Text.escape(e.getMessage()));
                }
            }
            case "rebuild" -> {
                Room r = requireRoom(args, 2, "/ih room rebuild <id>");
                plugin.rooms().rebuild(r);
                msg(s, "<green>Kamer " + r.id() + " herbouwd (snapshot + meubels).");
            }
            case "evict" -> {
                Room r = requireRoom(args, 2, "/ih room evict <id> [refund]");
                if (!r.isRented()) {
                    msg(s, "<red>Kamer is niet verhuurd.");
                    return;
                }
                plugin.rent().evict(r, args.length > 3 && args[3].equalsIgnoreCase("refund"));
                msg(s, "<green>Huurder uit kamer " + r.id() + " gezet. Spullen staan bij de receptie.");
            }
            case "setrenter" -> {
                Room r = requireRoom(args, 2, "/ih room setrenter <id> <speler> [dagen]");
                need(args, 4, "/ih room setrenter <id> <speler> [dagen]");
                OfflinePlayer op = offline(args[3]);
                if (op == null) {
                    msg(s, "<red>Speler onbekend.");
                    return;
                }
                if (r.isRented()) {
                    msg(s, "<red>Kamer is al verhuurd, gebruik eerst evict.");
                    return;
                }
                if (plugin.rooms().rentedBy(op.getUniqueId()) != null) {
                    msg(s, "<red>Die speler huurt al een kamer.");
                    return;
                }
                double days = args.length > 4 && num(args[4]) != null ? num(args[4]) : plugin.settings().periodDays;
                long now = System.currentTimeMillis();
                r.renter(op.getUniqueId());
                r.rentedSince(now);
                r.paidUntil(now + (long) (days * 86_400_000L));
                r.warnStage(0);
                r.furniture().clear();
                plugin.rooms().save(r);
                plugin.rooms().rebuild(r);
                if (op.getPlayer() != null && !plugin.players().get(op.getUniqueId()).layout().isEmpty()) {
                    plugin.furnitureService().applyLayout(r, op.getPlayer());
                }
                msg(s, "<green>" + op.getName() + " huurt nu kamer " + r.id() + " tot " + Text.date(r.paidUntil()) + ".");
            }
            case "addtime" -> {
                Room r = requireRoom(args, 2, "/ih room addtime <id> <dagen>");
                need(args, 4, "/ih room addtime <id> <dagen>");
                Double days = num(args[3]);
                if (days == null) throw new UsageException("/ih room addtime <id> <dagen>");
                if (!r.isRented()) {
                    msg(s, "<red>Kamer is niet verhuurd.");
                    return;
                }
                r.paidUntil(r.paidUntil() + (long) (days * 86_400_000L));
                r.warnStage(0);
                plugin.rooms().save(r);
                msg(s, "<green>Huur van " + r.id() + " loopt nu tot " + Text.date(r.paidUntil()) + ".");
            }
            case "setzone" -> {
                need(args, 4, "/ih room setzone <id|prefix*> <zone> [force]");
                Zone zone = plugin.zones().get(args[3]);
                if (zone == null) {
                    msg(s, "<red>Onbekende zone. Bestaande: " + String.join(", ", plugin.zones().all().keySet()));
                    return;
                }
                boolean force = args.length > 4 && args[4].equalsIgnoreCase("force");
                List<Room> targets = new ArrayList<>();
                if (args[2].endsWith("*")) {
                    String prefix = args[2].substring(0, args[2].length() - 1).toLowerCase(Locale.ROOT);
                    for (Room r : plugin.rooms().all()) if (r.id().startsWith(prefix)) targets.add(r);
                } else {
                    targets.add(requireRoom(args, 2, "/ih room setzone <id|prefix*> <zone> [force]"));
                }
                int done = 0;
                for (Room r : targets) {
                    int area = Zone.floorArea(r.bounds());
                    if (!zone.fitsArea(area) && !force) {
                        msg(s, "<red>" + r.id() + " (" + area + " m²) past niet in " + zone.id + " (min " + zone.minFloorArea
                                + ", max " + (zone.maxFloorArea <= 0 ? "-" : zone.maxFloorArea) + "). Gebruik 'force' om toch te zetten.");
                        continue;
                    }
                    r.zone(zone.id);
                    plugin.rooms().save(r);
                    if (r.isRented()) plugin.rooms().rebuild(r); // light / zone bonus may have changed
                    done++;
                }
                msg(s, "<green>" + done + " kamer(s) in zone <white>" + zone.id + "</white> gezet.");
            }
            case "tp" -> {
                Room r = requireRoom(args, 2, "/ih room tp <id>");
                Player p = requirePlayer(s);
                Location to = r.exitLocation();
                if (to == null) {
                    BlockPos a = r.anchor();
                    to = new Location(r.bukkitWorld(), a.x() + 0.5, a.y() + 1, a.z() + 0.5);
                }
                p.teleport(to);
            }
            default -> throw new UsageException("/ih room <create|bulk|clone|setlabel|delete|list|info|setdoor|setstorage|setnpc|setexit|setprice|setfacing|snapshot|rebuild|evict|setrenter|addtime|tp>");
        }
    }

    /**
     * Creates a room from a box: overlap check, auto-detection of door/safe/npc/facing, snapshot.
     * {@code admin} is used as fallback for facing/exit when no door is found (may be null).
     */
    private Room createRoom(CommandSender s, String id, World world, Box box, double price, Player admin) {
        if (!id.matches("[a-z0-9_-]{1,32}")) {
            msg(s, "<red>Ongeldig id " + Text.escape(id) + " (a-z 0-9 _ -).");
            return null;
        }
        if (plugin.rooms().get(id) != null) {
            msg(s, "<red>Kamer " + id + " bestaat al.");
            return null;
        }
        for (Room other : plugin.rooms().all()) {
            if (other.world().equals(world.getName()) && other.bounds().intersects(box)) {
                msg(s, "<red>" + id + " overlapt met kamer " + other.id() + ".");
                return null;
            }
        }
        Room r = new Room(id);
        r.world(world.getName());
        r.bounds(box);
        r.price(price);
        if (admin != null) {
            r.facing(admin.getFacing());
            r.exitLocation(admin.getLocation());
        }
        List<String> report = RoomDetector.detect(r, world);
        try {
            plugin.schematics().takeSnapshot(id, world, box);
        } catch (Exception e) {
            msg(s, "<red>Snapshot maken mislukt voor " + id + ": " + Text.escape(String.valueOf(e.getMessage())));
            return null;
        }
        plugin.rooms().add(r);
        msg(s, "<green>Kamer <white>" + id + "</white> (" + Text.escape(r.defaultName()) + ", "
                + plugin.economy().format(price) + ") aangemaakt: " + String.join("<gray>, ", report));
        return r;
    }

    private String nameOf(Room r) {
        if (r.renter() == null) return "-";
        String n = Bukkit.getOfflinePlayer(r.renter()).getName();
        return n == null ? plugin.players().get(r.renter()).lastName() : n;
    }

    private OfflinePlayer offline(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(name);
        return op != null && op.hasPlayedBefore() ? op : null;
    }

    // ------------------------------------------------------------------ furniture

    private void furniture(CommandSender s, String[] args) {
        need(args, 2, "/ih furniture <create|import|set|delete|list>");
        var cat = plugin.catalog();
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create", "import" -> {
                boolean imp = args[1].equalsIgnoreCase("import");
                String usage = imp ? "/ih furniture import <id> <categorie> <prijs> <bestand.schem>" : "/ih furniture create <id> <categorie> <prijs> [tier]";
                need(args, imp ? 6 : 5, usage);
                String id = args[2].toLowerCase(Locale.ROOT);
                if (!id.matches("[a-z0-9_-]{1,40}")) throw new UsageException(usage + "  (id: a-z 0-9 _ -)");
                if (cat.category(args[3]) == null) {
                    msg(s, "<red>Onbekende categorie. Bestaande: " + String.join(", ", cat.categories().keySet()));
                    return;
                }
                Double price = num(args[4]);
                if (price == null || price < 0) throw new UsageException(usage);
                String file;
                if (imp) {
                    file = args[5];
                    if (!new File(plugin.schematics().schematicDir(), file).exists()) {
                        msg(s, "<red>Bestand niet gevonden in plugins/InvasionHousing/schematics/.");
                        return;
                    }
                } else {
                    file = id + ".schem";
                    try {
                        plugin.schematics().saveClipboardOf(requirePlayer(s), file);
                    } catch (EmptyClipboardException e) {
                        msg(s, "<red>Je WorldEdit clipboard is leeg. Selecteer het meubel en doe //copy (sta op het ankerpunt).");
                        return;
                    } catch (Exception e) {
                        msg(s, "<red>Opslaan mislukt: " + Text.escape(String.valueOf(e.getMessage())));
                        return;
                    }
                }
                plugin.schematics().clearCache();
                FurnitureVariant v = cat.variant(id);
                if (v == null) v = new FurnitureVariant(id);
                v.category = args[3].toLowerCase(Locale.ROOT);
                if (v.display == null) v.display = "<white>" + id;
                v.schematic = file;
                v.price = price;
                v.tier = !imp && args.length > 5 && num(args[5]) != null ? num(args[5]).intValue() : Math.max(1, v.tier);
                if (v.icon == null) v.icon = cat.category(v.category).icon();
                if (v.permission == null) v.permission = "";
                v.buyable = true;
                cat.variants().put(id, v);
                cat.save();
                var fp = plugin.furnitureService().footprint(v, 0);
                String size = fp == null || fp.isEmpty() ? "<red>leeg!</red>" : (fp.bounds().maxX() - fp.bounds().minX() + 1) + "x"
                        + (fp.bounds().maxY() - fp.bounds().minY() + 1) + "x" + (fp.bounds().maxZ() - fp.bounds().minZ() + 1);
                msg(s, "<green>Meubel <white>" + id + "</white> opgeslagen in categorie " + v.category + " voor "
                        + plugin.economy().format(price) + " (grootte " + size + ").");
                msg(s, "<gray>Naam aanpassen: <yellow>/ih furniture set " + id + " display <gold>Mooi bed");
            }
            case "set" -> {
                need(args, 5, "/ih furniture set <id> <display|price|tier|icon|category|permission|buyable|schematic|lore> <waarde>");
                FurnitureVariant v = cat.variant(args[2]);
                if (v == null) {
                    msg(s, "<red>Onbekend meubel.");
                    return;
                }
                String field = args[3].toLowerCase(Locale.ROOT);
                String value = join(args, 4);
                switch (field) {
                    case "display", "name" -> v.display = value;
                    case "price" -> {
                        Double d = num(value);
                        if (d == null) throw new UsageException("prijs moet een getal zijn");
                        v.price = d;
                    }
                    case "tier" -> {
                        Double d = num(value);
                        if (d == null) throw new UsageException("tier moet een getal zijn");
                        v.tier = d.intValue();
                    }
                    case "icon" -> {
                        Material m = Material.matchMaterial(value);
                        if (m == null || !m.isItem()) throw new UsageException("onbekend item");
                        v.icon = m;
                    }
                    case "category" -> {
                        if (cat.category(value) == null) throw new UsageException("onbekende categorie");
                        v.category = value.toLowerCase(Locale.ROOT);
                    }
                    case "permission" -> v.permission = value.equalsIgnoreCase("none") ? "" : value;
                    case "buyable" -> v.buyable = Boolean.parseBoolean(value);
                    case "schematic" -> {
                        v.schematic = value;
                        plugin.schematics().clearCache();
                    }
                    case "lore" -> v.lore = value.equalsIgnoreCase("none") ? new ArrayList<>() : new ArrayList<>(List.of(value.split("\\|")));
                    default -> throw new UsageException("/ih furniture set <id> <display|price|tier|icon|category|permission|buyable|schematic|lore> <waarde>");
                }
                cat.save();
                msg(s, "<green>" + v.id + "." + field + " aangepast.");
            }
            case "delete" -> {
                need(args, 3, "/ih furniture delete <id>");
                FurnitureVariant v = cat.variant(args[2]);
                if (v == null) {
                    msg(s, "<red>Onbekend meubel.");
                    return;
                }
                cat.variants().remove(v.id);
                cat.save();
                int rooms = 0;
                for (Room r : plugin.rooms().all()) {
                    if (r.furniture().removeIf(f -> f.variantId().equals(v.id))) {
                        plugin.rooms().save(r);
                        plugin.rooms().rebuild(r);
                        rooms++;
                    }
                }
                msg(s, "<green>Meubel " + v.id + " verwijderd" + (rooms > 0 ? " (uit " + rooms + " kamers gehaald)." : "."));
            }
            case "list" -> {
                String filter = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : null;
                msg(s, "<gold>Meubels:");
                for (FurnitureVariant v : cat.variants().values()) {
                    if (filter != null && !v.category.equals(filter)) continue;
                    s.sendMessage(Messages.parse("<gray>- <white>" + v.id + "</white> [" + v.category + "] tier " + v.tier + " "
                            + plugin.economy().format(v.price) + (v.permission.isEmpty() ? "" : " perm:" + Text.escape(v.permission))
                            + (v.buyable ? "" : " <red>niet koopbaar") + " <reset>").append(Messages.parse(v.display)));
                }
            }
            default -> throw new UsageException("/ih furniture <create|import|set|delete|list>");
        }
    }

    private void category(CommandSender s, String[] args) {
        need(args, 2, "/ih category <add|remove|list>");
        var cat = plugin.catalog();
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "add" -> {
                need(args, 5, "/ih category add <id> <icon> <naam>");
                String id = args[2].toLowerCase(Locale.ROOT);
                Material icon = Material.matchMaterial(args[3]);
                if (icon == null || !icon.isItem()) throw new UsageException("/ih category add <id> <icon> <naam>  (onbekend icon)");
                cat.categories().put(id, new Category(id, join(args, 4), icon));
                cat.save();
                msg(s, "<green>Categorie " + id + " opgeslagen.");
            }
            case "remove" -> {
                need(args, 3, "/ih category remove <id>");
                String id = args[2].toLowerCase(Locale.ROOT);
                if (!cat.inCategory(id).isEmpty()) {
                    msg(s, "<red>Er zitten nog meubels in deze categorie.");
                    return;
                }
                if (cat.categories().remove(id) == null) msg(s, "<red>Onbekende categorie.");
                else {
                    cat.save();
                    msg(s, "<green>Categorie " + id + " verwijderd.");
                }
            }
            case "list" -> {
                msg(s, "<gold>Categorieën:");
                for (Category c : cat.categories().values()) {
                    s.sendMessage(Messages.parse("<gray>- <white>" + c.id() + "</white> (" + cat.inCategory(c.id()).size() + " meubels) ")
                            .append(Messages.parse(c.display())));
                }
            }
            default -> throw new UsageException("/ih category <add|remove|list>");
        }
    }

    // ------------------------------------------------------------------ players

    private void player(CommandSender s, String[] args) {
        need(args, 3, "/ih player <info|unlock|lock|upgrade|resetlayout> <speler> ...");
        OfflinePlayer op = offline(args[2]);
        if (op == null) {
            msg(s, "<red>Speler onbekend.");
            return;
        }
        PlayerData d = plugin.players().get(op.getUniqueId());
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "info" -> {
                Room r = plugin.rooms().rentedBy(op.getUniqueId());
                msg(s, "<gold>" + op.getName() + "<gray>: kamer <white>" + (r == null ? "-" : r.id() + " tot " + Text.date(r.paidUntil())));
                StringBuilder up = new StringBuilder();
                for (UpgradeType t : UpgradeType.values()) up.append(t.key).append('=').append(plugin.upgrades().level(op.getUniqueId(), t)).append(' ');
                s.sendMessage(Messages.parse("<gray>Upgrades: <white>" + up));
                s.sendMessage(Messages.parse("<gray>Unlocked: <white>" + String.join(", ", d.unlocked())));
                StringBuilder lay = new StringBuilder();
                for (PlacedFurniture f : d.layout().values()) lay.append(f.category()).append('=').append(f.variantId()).append(' ');
                s.sendMessage(Messages.parse("<gray>Layout: <white>" + lay));
                s.sendMessage(Messages.parse("<gray>Pakketten bij receptie: <white>" + plugin.reception().parcelsOf(op.getUniqueId()).size()));
            }
            case "unlock", "lock" -> {
                need(args, 4, "/ih player " + args[1] + " <speler> <meubel>");
                FurnitureVariant v = plugin.catalog().variant(args[3]);
                if (v == null) {
                    msg(s, "<red>Onbekend meubel.");
                    return;
                }
                if (args[1].equalsIgnoreCase("unlock")) d.unlocked().add(v.id);
                else d.unlocked().remove(v.id);
                plugin.players().save(d);
                msg(s, "<green>" + v.id + (args[1].equalsIgnoreCase("unlock") ? " unlocked" : " gelocked") + " voor " + op.getName() + ".");
            }
            case "upgrade" -> {
                need(args, 5, "/ih player upgrade <speler> <upgrade> <level>");
                UpgradeType t = UpgradeType.byKey(args[3]);
                Double lvl = num(args[4]);
                if (t == null || lvl == null) throw new UsageException("/ih player upgrade <speler> <kluis|extra-kisten|deur|slots|licht|sfeer> <level>");
                plugin.upgrades().set(d, t, lvl.intValue());
                Room r = plugin.rooms().rentedBy(op.getUniqueId());
                if (r != null && t == UpgradeType.LIGHT) plugin.rooms().rebuild(r);
                msg(s, "<green>" + t.key + " van " + op.getName() + " is nu level " + plugin.upgrades().level(op.getUniqueId(), t) + ".");
            }
            case "resetlayout" -> {
                d.layout().clear();
                plugin.players().save(d);
                msg(s, "<green>Opgeslagen inrichting van " + op.getName() + " gewist.");
            }
            default -> throw new UsageException("/ih player <info|unlock|lock|upgrade|resetlayout> <speler> ...");
        }
    }

    // ------------------------------------------------------------------ reception

    private void reception(CommandSender s, String[] args) {
        need(args, 2, "/ih reception <create|delete|list|parcels|open>");
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                need(args, 3, "/ih reception create <id>");
                plugin.reception().setReception(args[2], requirePlayer(s).getLocation());
                msg(s, "<green>Receptie " + args[2].toLowerCase(Locale.ROOT) + " staat nu op je positie.");
            }
            case "delete" -> {
                need(args, 3, "/ih reception delete <id>");
                msg(s, plugin.reception().removeReception(args[2]) ? "<green>Receptie verwijderd." : "<red>Onbekende receptie.");
            }
            case "list" -> {
                msg(s, "<gold>Recepties:");
                for (var e : plugin.reception().receptions().entrySet()) {
                    Location l = e.getValue();
                    s.sendMessage(Messages.parse("<gray>- <white>" + e.getKey() + "</white> " + l.getWorld().getName() + " "
                            + l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ()));
                }
            }
            case "parcels" -> {
                need(args, 3, "/ih reception parcels <speler>");
                OfflinePlayer op = offline(args[2]);
                if (op == null) {
                    msg(s, "<red>Speler onbekend.");
                    return;
                }
                List<Parcel> list = plugin.reception().parcelsOf(op.getUniqueId());
                msg(s, "<gold>Pakketten van " + op.getName() + ": " + list.size());
                for (Parcel p : list) {
                    s.sendMessage(Messages.parse("<gray>- #" + p.id + " uit <white>" + Text.escape(p.roomName) + "</white>: "
                            + p.itemCount() + " items, verloopt " + Text.date(p.expires)));
                }
            }
            case "open" -> new ReceptionMenu(plugin, requirePlayer(s)).open();
            default -> throw new UsageException("/ih reception <create|delete|list|parcels|open>");
        }
    }

    // ------------------------------------------------------------------ zones

    private void zone(CommandSender s, String[] args) {
        need(args, 2, "/ih zone <list|info|create|delete|set|default>");
        var zones = plugin.zones();
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "list" -> {
                msg(s, "<gold>Zones (standaard: " + zones.defaultZone() + "):");
                for (Zone z : zones.all().values()) {
                    List<Room> rooms = zones.rooms(z);
                    long free = rooms.stream().filter(r -> !r.isRented()).count();
                    s.sendMessage(Messages.parse("<gray>- <white>" + z.id + "</white> " + rooms.size() + " kamers (" + free + " vrij), prijs x"
                            + z.priceMultiplier + (z.permission.isEmpty() ? "" : ", perm " + Text.escape(z.permission)) + " ")
                            .append(Messages.parse(z.display)));
                }
            }
            case "info" -> {
                need(args, 3, "/ih zone info <zone>");
                Zone z = zones.get(args[2]);
                if (z == null) {
                    msg(s, "<red>Onbekende zone.");
                    return;
                }
                msg(s, "<gold>Zone " + z.id + " <gray>(" + zones.rooms(z).size() + " kamers)");
                for (var e : z.toMap().entrySet()) {
                    s.sendMessage(Messages.parse("<gray>" + e.getKey() + ": <white>" + Text.escape(String.valueOf(e.getValue()))));
                }
                s.sendMessage(Messages.parse("<gray>Spelers zien:"));
                for (String line : zones.describe(z)) s.sendMessage(Messages.parse("  " + line));
            }
            case "create" -> {
                need(args, 3, "/ih zone create <zone>");
                String id = args[2].toLowerCase(Locale.ROOT);
                if (!id.matches("[a-z0-9_-]{1,32}")) throw new UsageException("/ih zone create <zone>  (a-z 0-9 _ -)");
                if (zones.get(id) != null) {
                    msg(s, "<red>Zone bestaat al.");
                    return;
                }
                zones.all().put(id, new Zone(id));
                zones.save();
                msg(s, "<green>Zone " + id + " aangemaakt (alles neutraal). Pas aan met <yellow>/ih zone set " + id + " <eigenschap> <waarde>");
            }
            case "delete" -> {
                need(args, 3, "/ih zone delete <zone>");
                Zone z = zones.get(args[2]);
                if (z == null || z.id.equals(zones.defaultZone())) {
                    msg(s, "<red>Onbekende zone of de standaardzone (kies eerst een andere met /ih zone default).");
                    return;
                }
                for (Room r : zones.rooms(z)) {
                    r.zone(null);
                    plugin.rooms().save(r);
                }
                zones.all().remove(z.id);
                zones.save();
                msg(s, "<green>Zone " + z.id + " verwijderd; de kamers vallen nu onder " + zones.defaultZone() + ".");
            }
            case "default" -> {
                need(args, 3, "/ih zone default <zone>");
                Zone z = zones.get(args[2]);
                if (z == null) {
                    msg(s, "<red>Onbekende zone.");
                    return;
                }
                zones.defaultZone(z.id);
                zones.save();
                msg(s, "<green>Kamers zonder zone vallen nu onder " + z.id + ".");
            }
            case "set" -> {
                need(args, 5, "/ih zone set <zone> <eigenschap> <waarde>");
                Zone z = zones.get(args[2]);
                if (z == null) {
                    msg(s, "<red>Onbekende zone.");
                    return;
                }
                String error = z.set(args[3], join(args, 4));
                if (error != null) {
                    msg(s, "<red>" + error + ". Eigenschappen: " + String.join(", ", Zone.PROPERTIES));
                    return;
                }
                zones.save();
                for (Room r : zones.rooms(z)) if (r.isRented()) plugin.rooms().rebuild(r);
                msg(s, "<green>" + z.id + "." + args[3].toLowerCase(Locale.ROOT) + " aangepast.");
                if (args[3].toLowerCase(Locale.ROOT).contains("floor-area")) {
                    for (Room r : zones.rooms(z)) {
                        if (!z.fitsArea(Zone.floorArea(r.bounds()))) msg(s, "<gold>Let op: " + r.id() + " voldoet niet meer aan de grootte-eis.");
                    }
                }
            }
            default -> throw new UsageException("/ih zone <list|info|create|delete|set|default>");
        }
    }

    // ------------------------------------------------------------------ tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 5 && args[0].equalsIgnoreCase("room") && args[1].equalsIgnoreCase("setzone")) {
            return "force".startsWith(args[4].toLowerCase(Locale.ROOT)) ? List.of("force") : List.of();
        }
        List<String> options = switch (args.length) {
            case 1 -> List.of("reload", "config", "room", "furniture", "category", "player", "reception", "zone", "tick", "help");
            case 2 -> switch (args[0].toLowerCase(Locale.ROOT)) {
                case "config" -> List.of("get", "set");
                case "room" -> List.of("create", "bulk", "clone", "setlabel", "setzone", "delete", "list", "info", "setdoor", "setstorage", "setnpc", "setexit",
                        "setprice", "setfacing", "snapshot", "rebuild", "evict", "setrenter", "addtime", "tp");
                case "furniture" -> List.of("create", "import", "set", "delete", "list");
                case "category" -> List.of("add", "remove", "list");
                case "player" -> List.of("info", "unlock", "lock", "upgrade", "resetlayout");
                case "reception" -> List.of("create", "delete", "list", "parcels", "open");
                case "zone" -> List.of("list", "info", "create", "delete", "set", "default");
                default -> List.<String>of();
            };
            case 3 -> switch (args[0].toLowerCase(Locale.ROOT)) {
                case "config" -> new ArrayList<>(plugin.getConfig().getKeys(true));
                case "room" -> args[1].matches("(?i)create|bulk") ? List.<String>of()
                        : plugin.rooms().all().stream().map(Room::id).toList();
                case "furniture" -> args[1].equalsIgnoreCase("list") ? new ArrayList<>(plugin.catalog().categories().keySet())
                        : args[1].matches("(?i)set|delete") ? new ArrayList<>(plugin.catalog().variants().keySet()) : List.<String>of();
                case "category" -> args[1].equalsIgnoreCase("remove") ? new ArrayList<>(plugin.catalog().categories().keySet()) : List.<String>of();
                case "zone" -> args[1].equalsIgnoreCase("list") || args[1].equalsIgnoreCase("create") ? List.<String>of()
                        : new ArrayList<>(plugin.zones().all().keySet());
                case "player" -> null;
                case "reception" -> args[1].equalsIgnoreCase("parcels") ? null
                        : args[1].equalsIgnoreCase("delete") ? new ArrayList<>(plugin.reception().receptions().keySet()) : List.<String>of();
                default -> List.<String>of();
            };
            case 4 -> switch (args[0].toLowerCase(Locale.ROOT)) {
                case "room" -> switch (args[1].toLowerCase(Locale.ROOT)) {
                    case "setrenter" -> null;
                    case "setfacing" -> List.of("north", "east", "south", "west");
                    case "evict" -> List.of("refund");
                    case "snapshot" -> List.of("force");
                    case "setnpc", "setexit" -> List.of("remove");
                    case "setzone" -> new ArrayList<>(plugin.zones().all().keySet());
                    default -> List.<String>of();
                };
                case "furniture" -> args[1].matches("(?i)create|import") ? new ArrayList<>(plugin.catalog().categories().keySet())
                        : args[1].equalsIgnoreCase("set") ? List.of("display", "price", "tier", "icon", "category", "permission", "buyable", "schematic", "lore")
                        : List.<String>of();
                case "zone" -> args[1].equalsIgnoreCase("set") ? Zone.PROPERTIES : List.<String>of();
                case "player" -> args[1].matches("(?i)unlock|lock") ? new ArrayList<>(plugin.catalog().variants().keySet())
                        : args[1].equalsIgnoreCase("upgrade") ? Arrays.stream(UpgradeType.values()).map(t -> t.key).toList() : List.<String>of();
                default -> List.<String>of();
            };
            case 6 -> args[0].equalsIgnoreCase("furniture") && args[1].equalsIgnoreCase("import")
                    ? Arrays.stream(plugin.schematics().schematicDir().list() == null ? new String[0] : plugin.schematics().schematicDir().list()).toList()
                    : List.<String>of();
            default -> List.<String>of();
        };
        if (options == null) return null; // player names
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) if (o.toLowerCase(Locale.ROOT).startsWith(last)) out.add(o);
        return out;
    }
}
