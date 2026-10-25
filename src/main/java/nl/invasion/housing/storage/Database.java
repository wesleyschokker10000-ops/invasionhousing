package nl.invasion.housing.storage;

import nl.invasion.housing.model.Parcel;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * SQLite persistence. All state lives in memory; reads happen once on startup and every write is
 * serialized on the main thread and then executed on a single background thread, in order.
 */
public final class Database {

    private final Logger log;
    private final Connection connection;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "InvasionHousing-DB");
        t.setDaemon(true);
        return t;
    });

    public Database(File file, Logger log) throws SQLException {
        this.log = log;
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException ignored) {
            // Paper bundles the driver; DriverManager will still find it via SPI
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement s = connection.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("CREATE TABLE IF NOT EXISTS rooms (id TEXT PRIMARY KEY, data TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS room_storage (room_id TEXT NOT NULL, page INTEGER NOT NULL, items BLOB, PRIMARY KEY (room_id, page))");
            s.execute("CREATE TABLE IF NOT EXISTS players (uuid TEXT PRIMARY KEY, data TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS parcels (id INTEGER PRIMARY KEY AUTOINCREMENT, uuid TEXT NOT NULL, room_name TEXT, created INTEGER, expires INTEGER, items BLOB)");
        }
        try (Statement s = connection.createStatement()) {
            s.execute("ALTER TABLE parcels ADD COLUMN warned INTEGER DEFAULT 0");
        } catch (SQLException ignored) {
            // column already exists
        }
    }

    // ------------------------------------------------------------------ reads (startup)

    public synchronized Map<String, String> loadRooms() throws SQLException {
        Map<String, String> out = new HashMap<>();
        try (Statement s = connection.createStatement(); ResultSet rs = s.executeQuery("SELECT id, data FROM rooms")) {
            while (rs.next()) out.put(rs.getString(1), rs.getString(2));
        }
        return out;
    }

    public synchronized Map<String, List<ItemStack[]>> loadStorage() throws SQLException {
        Map<String, List<ItemStack[]>> out = new HashMap<>();
        try (Statement s = connection.createStatement();
             ResultSet rs = s.executeQuery("SELECT room_id, page, items FROM room_storage ORDER BY room_id, page")) {
            while (rs.next()) {
                List<ItemStack[]> pages = out.computeIfAbsent(rs.getString(1), k -> new ArrayList<>());
                int page = rs.getInt(2);
                while (pages.size() <= page) pages.add(new ItemStack[0]);
                pages.set(page, decode(rs.getBytes(3)));
            }
        }
        return out;
    }

    public synchronized Map<UUID, String> loadPlayers() throws SQLException {
        Map<UUID, String> out = new HashMap<>();
        try (Statement s = connection.createStatement(); ResultSet rs = s.executeQuery("SELECT uuid, data FROM players")) {
            while (rs.next()) out.put(UUID.fromString(rs.getString(1)), rs.getString(2));
        }
        return out;
    }

    public synchronized List<Parcel> loadParcels() throws SQLException {
        List<Parcel> out = new ArrayList<>();
        try (Statement s = connection.createStatement();
             ResultSet rs = s.executeQuery("SELECT id, uuid, room_name, created, expires, items, warned FROM parcels")) {
            while (rs.next()) {
                Parcel p = new Parcel(rs.getLong(1), UUID.fromString(rs.getString(2)), rs.getString(3),
                        rs.getLong(4), rs.getLong(5), decode(rs.getBytes(6)));
                p.warned = rs.getInt(7) != 0;
                out.add(p);
            }
        }
        return out;
    }

    /** Parcels need their generated id right away, so this insert runs synchronously. */
    public long insertParcel(Parcel p) {
        flush(); // keep ordering with queued writes; must not hold the lock while waiting
        synchronized (this) {
            return insertParcelNow(p);
        }
    }

    private long insertParcelNow(Parcel p) {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO parcels (uuid, room_name, created, expires, items) VALUES (?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, p.owner.toString());
            ps.setString(2, p.roomName);
            ps.setLong(3, p.created);
            ps.setLong(4, p.expires);
            ps.setBytes(5, encode(p.items));
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) return rs.getLong(1);
            }
        } catch (SQLException e) {
            log.log(Level.SEVERE, "Kon pakket niet opslaan", e);
        }
        return -1;
    }

    // ------------------------------------------------------------------ async writes

    public void saveRoom(String id, String yaml) {
        exec("INSERT OR REPLACE INTO rooms (id, data) VALUES (?,?)", id, yaml);
    }

    public void deleteRoom(String id) {
        exec("DELETE FROM rooms WHERE id=?", id);
        exec("DELETE FROM room_storage WHERE room_id=?", id);
    }

    public void saveStorage(String roomId, List<ItemStack[]> pages) {
        List<byte[]> encoded = new ArrayList<>();
        for (ItemStack[] page : pages) encoded.add(encode(page));
        writer.execute(() -> {
            synchronized (this) {
                try {
                    connection.setAutoCommit(false);
                    try (PreparedStatement del = connection.prepareStatement("DELETE FROM room_storage WHERE room_id=?")) {
                        del.setString(1, roomId);
                        del.executeUpdate();
                    }
                    try (PreparedStatement ins = connection.prepareStatement(
                            "INSERT INTO room_storage (room_id, page, items) VALUES (?,?,?)")) {
                        for (int i = 0; i < encoded.size(); i++) {
                            ins.setString(1, roomId);
                            ins.setInt(2, i);
                            ins.setBytes(3, encoded.get(i));
                            ins.addBatch();
                        }
                        ins.executeBatch();
                    }
                    connection.commit();
                } catch (SQLException e) {
                    log.log(Level.SEVERE, "Kon kluis van kamer " + roomId + " niet opslaan", e);
                    try { connection.rollback(); } catch (SQLException ignored) { }
                } finally {
                    try { connection.setAutoCommit(true); } catch (SQLException ignored) { }
                }
            }
        });
    }

    public void savePlayer(UUID uuid, String yaml) {
        exec("INSERT OR REPLACE INTO players (uuid, data) VALUES (?,?)", uuid.toString(), yaml);
    }

    public void updateParcel(Parcel p) {
        exec("UPDATE parcels SET items=? WHERE id=?", encode(p.items), p.id);
    }

    public void markParcelWarned(long id) {
        exec("UPDATE parcels SET warned=1 WHERE id=?", id);
    }

    public void deleteParcel(long id) {
        exec("DELETE FROM parcels WHERE id=?", id);
    }

    private void exec(String sql, Object... params) {
        writer.execute(() -> {
            synchronized (this) {
                try (PreparedStatement ps = connection.prepareStatement(sql)) {
                    for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
                    ps.executeUpdate();
                } catch (SQLException e) {
                    log.log(Level.SEVERE, "Database fout bij: " + sql, e);
                }
            }
        });
    }

    /** Blocks until all queued writes are done. */
    public void flush() {
        try {
            writer.submit(() -> { }).get(30, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.log(Level.WARNING, "Wachten op database writes mislukt", e);
        }
    }

    public void close() {
        writer.shutdown();
        try {
            writer.awaitTermination(30, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        try {
            connection.close();
        } catch (SQLException ignored) {
        }
    }

    // ------------------------------------------------------------------ item (de)serialization

    public static byte[] encode(ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) copy[i] = items[i] == null ? ItemStack.empty() : items[i];
        return ItemStack.serializeItemsAsBytes(copy);
    }

    public static ItemStack[] decode(byte[] data) {
        if (data == null || data.length == 0) return new ItemStack[0];
        ItemStack[] items = ItemStack.deserializeItemsFromBytes(data);
        for (int i = 0; i < items.length; i++) if (items[i] != null && items[i].isEmpty()) items[i] = null;
        return items;
    }
}
