package nl.invasion.housing;

import nl.invasion.housing.command.AdminCommand;
import nl.invasion.housing.command.RoomCommand;
import nl.invasion.housing.config.Messages;
import nl.invasion.housing.config.Settings;
import nl.invasion.housing.gui.ChatPrompt;
import nl.invasion.housing.gui.MenuListener;
import nl.invasion.housing.hook.EconomyHook;
import nl.invasion.housing.hook.SchematicService;
import nl.invasion.housing.hook.WorldGuardHook;
import nl.invasion.housing.listener.PlayerListener;
import nl.invasion.housing.listener.ProtectionListener;
import nl.invasion.housing.listener.RoomInteractListener;
import nl.invasion.housing.npc.FancyNpcBackend;
import nl.invasion.housing.npc.NpcBackend;
import nl.invasion.housing.npc.NpcManager;
import nl.invasion.housing.npc.VanillaNpcBackend;
import nl.invasion.housing.placement.PlacementManager;
import nl.invasion.housing.service.AtmosphereTask;
import nl.invasion.housing.service.FurnitureCatalog;
import nl.invasion.housing.service.FurnitureService;
import nl.invasion.housing.service.PlayerActions;
import nl.invasion.housing.service.PlayerStore;
import nl.invasion.housing.service.ReceptionService;
import nl.invasion.housing.service.RentService;
import nl.invasion.housing.service.RoomManager;
import nl.invasion.housing.service.StorageService;
import nl.invasion.housing.service.UpgradeService;
import nl.invasion.housing.service.ZoneService;
import nl.invasion.housing.storage.Database;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.logging.Level;

public final class InvasionHousing extends JavaPlugin {

    private Settings settings;
    private Messages messages;
    private Database database;
    private EconomyHook economy;
    private WorldGuardHook worldGuard;
    private SchematicService schematics;
    private PlayerStore players;
    private FurnitureCatalog catalog;
    private UpgradeService upgrades;
    private RoomManager rooms;
    private FurnitureService furnitureService;
    private RentService rent;
    private ReceptionService reception;
    private ZoneService zones;
    private StorageService storage;
    private PlacementManager placement;
    private NpcManager npcs;
    private PlayerActions actions;
    private ChatPrompt chatPrompt;
    private BukkitTask rentTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();

        economy = new EconomyHook();
        if (!economy.setup()) getLogger().warning("Geen Vault economy gevonden! Betalingen werken pas als er een economy-plugin is.");

        try {
            database = new Database(new File(getDataFolder(), settings.databaseFile), getLogger());
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Kon de database niet openen, plugin wordt uitgeschakeld", e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        if (Bukkit.getPluginManager().isPluginEnabled("WorldGuard") && settings.worldGuardEnabled) {
            worldGuard = new WorldGuardHook(getLogger());
            getLogger().info("WorldGuard gevonden: elke kamer krijgt een regio.");
        }

        schematics = new SchematicService(getDataFolder());
        players = new PlayerStore(this);
        catalog = new FurnitureCatalog(this);
        upgrades = new UpgradeService(this);
        rooms = new RoomManager(this);
        furnitureService = new FurnitureService(this);
        rent = new RentService(this);
        reception = new ReceptionService(this);
        zones = new ZoneService(this);
        storage = new StorageService();
        placement = new PlacementManager(this);
        actions = new PlayerActions(this);
        chatPrompt = new ChatPrompt(this);

        try {
            catalog.load();
            zones.load();
            players.load();
            rooms.load();
            reception.load();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Data laden mislukt, plugin wordt uitgeschakeld", e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        NpcBackend backend;
        if (Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) {
            backend = new FancyNpcBackend(this);
            getLogger().info("FancyNpcs gevonden: NPC's via FancyNpcs.");
        } else {
            backend = new VanillaNpcBackend(this);
            getLogger().info("FancyNpcs niet gevonden: NPC's als villagers.");
        }
        npcs = new NpcManager(this, backend);

        var pm = Bukkit.getPluginManager();
        pm.registerEvents(new MenuListener(), this);
        pm.registerEvents(chatPrompt, this);
        pm.registerEvents(placement, this);
        pm.registerEvents(new RoomInteractListener(this), this);
        pm.registerEvents(new ProtectionListener(this), this);
        pm.registerEvents(new PlayerListener(this), this);

        RoomCommand roomCmd = new RoomCommand(this);
        AdminCommand adminCmd = new AdminCommand(this);
        bind("kamer", roomCmd);
        bind("invasionhousing", adminCmd);

        if (worldGuard != null) for (var r : rooms.all()) rooms.save(r);

        Bukkit.getScheduler().runTaskTimer(this, npcs::tick, 20L, 10L);
        Bukkit.getScheduler().runTaskTimer(this, placement::tick, 20L, 3L);
        Bukkit.getScheduler().runTaskTimer(this, new AtmosphereTask(this), 40L, 20L);
        startRentTask();

        getLogger().info("InvasionHousing geladen: " + rooms.all().size() + " kamers, " + zones.all().size() + " zones, "
                + catalog.variants().size() + " meubels, NPC: " + npcs.backendName());
    }

    private void bind(String name, Object executor) {
        PluginCommand c = getCommand(name);
        if (c == null) return;
        c.setExecutor((org.bukkit.command.CommandExecutor) executor);
        c.setTabCompleter((org.bukkit.command.TabCompleter) executor);
    }

    private void startRentTask() {
        if (rentTask != null) rentTask.cancel();
        rentTask = Bukkit.getScheduler().runTaskTimer(this, rent::tick, 100L, settings.checkIntervalSeconds * 20L);
    }

    private void loadSettings() {
        reloadConfig();
        settings = new Settings(getConfig(), getLogger());
        messages = new Messages(this);
    }

    /** /ih reload: config, messages, furniture catalog. Rooms and players stay in memory. */
    public void reload() {
        loadSettings();
        catalog.load();
        zones.load();
        schematics.clearCache();
        if (worldGuard != null) for (var r : rooms.all()) rooms.save(r);
        npcs.spawnReceptions();
        startRentTask();
    }

    @Override
    public void onDisable() {
        if (storage != null) storage.closeAll();
        if (placement != null) placement.cancelAll();
        if (npcs != null) npcs.shutdown();
        if (database != null) database.close();
    }

    public Settings settings() { return settings; }
    public Messages messages() { return messages; }
    public Database database() { return database; }
    public EconomyHook economy() { return economy; }
    public WorldGuardHook worldGuard() { return worldGuard; }
    public SchematicService schematics() { return schematics; }
    public PlayerStore players() { return players; }
    public FurnitureCatalog catalog() { return catalog; }
    public UpgradeService upgrades() { return upgrades; }
    public RoomManager rooms() { return rooms; }
    public FurnitureService furnitureService() { return furnitureService; }
    public RentService rent() { return rent; }
    public ReceptionService reception() { return reception; }
    public ZoneService zones() { return zones; }
    public StorageService storage() { return storage; }
    public PlacementManager placement() { return placement; }
    public NpcManager npcs() { return npcs; }
    public PlayerActions actions() { return actions; }
    public ChatPrompt chatPrompt() { return chatPrompt; }
}
