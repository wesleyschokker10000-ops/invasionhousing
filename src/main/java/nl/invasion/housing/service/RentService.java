package nl.invasion.housing.service;

import nl.invasion.housing.InvasionHousing;
import nl.invasion.housing.config.Messages;
import nl.invasion.housing.config.Settings;
import nl.invasion.housing.model.PlayerData;
import nl.invasion.housing.model.Room;
import nl.invasion.housing.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class RentService {

    public enum EndReason { LEFT, EXPIRED, EVICTED, DELETED }

    private final InvasionHousing plugin;

    public RentService(InvasionHousing plugin) {
        this.plugin = plugin;
    }

    private Settings s() {
        return plugin.settings();
    }

    private Messages m() {
        return plugin.messages();
    }

    // ------------------------------------------------------------------ renting

    public boolean rent(Player p, Room room) {
        if (room.isRented()) {
            m().send(p, "rent.taken");
            return false;
        }
        Room current = plugin.rooms().rentedBy(p.getUniqueId());
        if (current != null) {
            m().send(p, "rent.already", "room", current.displayName());
            return false;
        }
        if (!plugin.schematics().snapshotFile(room.id()).exists()) {
            m().send(p, "rent.not-ready");
            return false;
        }
        nl.invasion.housing.model.Zone zone = plugin.zones().of(room);
        if (!plugin.zones().mayRent(p, zone)) {
            m().send(p, "zone.no-permission", "zone_mm", zone.display);
            return false;
        }
        double price = plugin.zones().price(room);
        if (!plugin.economy().withdraw(p, price)) {
            m().send(p, "rent.no-money", "price", plugin.economy().format(price));
            return false;
        }
        long now = System.currentTimeMillis();
        room.renter(p.getUniqueId());
        room.rentedSince(now);
        room.paidUntil(now + s().periodMillis());
        room.warnStage(0);
        room.furniture().clear();
        plugin.rooms().save(room);

        m().send(p, "rent.success", "room", room.displayName(), "price", plugin.economy().format(price),
                "days", s().periodDays);

        PlayerData d = plugin.players().get(p.getUniqueId());
        plugin.rooms().rebuild(room);
        if (!d.layout().isEmpty()) {
            var r = plugin.furnitureService().applyLayout(room, p);
            m().send(p, "rent.layout-applied", "placed", r.placed(), "total", r.total());
            if (!r.missing().isEmpty()) {
                m().send(p, "rent.layout-missing", "items_mm", String.join("<gray>, ", r.missing()));
            }
        }
        if (s().teleportAfterRent && room.exitLocation() != null) p.teleport(room.exitLocation());
        return true;
    }

    /** Pays one extra period in advance. */
    public boolean extend(Player p) {
        return extend(p, plugin.rooms().rentedBy(p.getUniqueId()));
    }

    /** Pays one extra period in advance, with the payer's own money (renter or a manager). */
    public boolean extend(Player p, Room room) {
        if (room == null || !room.isRented() || !room.can(p.getUniqueId(), nl.invasion.housing.model.RoomPerm.MANAGE)) {
            m().send(p, "no-room");
            return false;
        }
        long now = System.currentTimeMillis();
        long max = now + s().periodMillis() * s().maxPrepaidPeriods;
        if (room.paidUntil() + s().periodMillis() > max) {
            m().send(p, "extend.max", "periods", s().maxPrepaidPeriods);
            return false;
        }
        double price = plugin.zones().price(room);
        if (!plugin.economy().withdraw(p, price)) {
            m().send(p, "rent.no-money", "price", plugin.economy().format(price));
            return false;
        }
        room.paidUntil(Math.max(room.paidUntil(), now) + s().periodMillis());
        room.warnStage(0);
        plugin.rooms().save(room);
        m().send(p, "extend.success", "until", Text.date(room.paidUntil()), "left", Text.duration(room.paidUntil() - now));
        return true;
    }

    public double refundFor(Room room) {
        if (!s().refundOnLeave) return 0;
        double full = refund(plugin.zones().price(room), room.paidUntil(), System.currentTimeMillis(), s().periodMillis());
        return Math.floor(full * plugin.zones().refundPercent(room)) / 100.0;
    }

    /** Pro-rata refund for the unused (prepaid) time, rounded down to cents. */
    public static double refund(double pricePerPeriod, long paidUntil, long now, long periodMillis) {
        long left = paidUntil - now;
        if (left <= 0 || periodMillis <= 0) return 0;
        double amount = pricePerPeriod * ((double) left / periodMillis);
        return Math.floor(amount * 100 + 1e-6) / 100.0;
    }

    public void leave(Player p) {
        Room room = plugin.rooms().rentedBy(p.getUniqueId());
        if (room == null) {
            m().send(p, "no-room");
            return;
        }
        double refund = refundFor(room);
        String name = room.displayName(); // the custom name is gone after end()
        plugin.economy().deposit(p, refund);
        end(room, EndReason.LEFT);
        m().send(p, "leave.success", "room", name, "refund", plugin.economy().format(refund));
    }

    public void evict(Room room, boolean refund) {
        if (!room.isRented()) return;
        UUID renter = room.renter();
        double amount = refund ? refundFor(room) : 0;
        if (amount > 0) plugin.economy().deposit(Bukkit.getOfflinePlayer(renter), amount);
        end(room, EndReason.EVICTED);
        plugin.players().notify(renter, m().raw("evicted").replace("<refund>", plugin.economy().format(amount)));
    }

    /**
     * Ends a rental: storage goes to the reception, furniture is wiped (layout and unlocks stay
     * with the player) and the room is restored to its default snapshot.
     */
    public void end(Room room, EndReason reason) {
        UUID renter = room.renter();
        if (renter == null) return;
        plugin.storage().closeViewers(room);
        plugin.placement().cancelFor(renter);
        plugin.npcs().removeRoomNpc(room);

        List<ItemStack> items = new ArrayList<>();
        for (ItemStack[] page : room.storage())
            for (ItemStack i : page) if (i != null && !i.isEmpty()) items.add(i);
        if (!items.isEmpty()) {
            plugin.reception().createParcel(renter, room.displayName(), items.toArray(ItemStack[]::new));
            plugin.players().notify(renter, m().raw("reception.parcel-created")
                    .replace("<days>", String.valueOf(s().receptionHoldDays)));
        }

        if (!s().upgradesFollowPlayer) {
            PlayerData d = plugin.players().get(renter);
            d.upgrades().clear();
            plugin.players().save(d);
        }

        for (UUID member : room.members().keySet()) {
            plugin.players().notify(member, m().raw("members.room-ended").replace("<room>", Text.escape(room.displayName())));
        }
        plugin.rooms().evacuate(room);
        room.resetRental();
        if (reason != EndReason.DELETED) {
            plugin.rooms().save(room);
            plugin.rooms().saveStorage(room);
            plugin.rooms().rebuild(room);
        }
    }

    // ------------------------------------------------------------------ periodic check

    /** Rent is never renewed automatically: players extend with /kamer verlengen before it runs out. */
    private void expire(Room room, UUID renter) {
        String name = room.displayName();
        end(room, EndReason.EXPIRED);
        plugin.players().notify(renter, m().raw("renew.expired").replace("<room>", Text.escape(name)));
    }

    public void tick() {
        long now = System.currentTimeMillis();
        for (Room room : new ArrayList<>(plugin.rooms().all())) {
            if (!room.isRented()) continue;
            UUID renter = room.renter();
            if (now >= room.paidUntil()) {
                expire(room, renter);
                continue;
            }
            // number of thresholds we're already past, e.g. [2d,1d,1h] with 20h left -> 2
            long left = room.paidUntil() - now;
            int stage = 0;
            for (long t : s().warnings) if (left <= t) stage++;
            if (stage > room.warnStage()) {
                room.warnStage(stage);
                plugin.rooms().save(room);
                plugin.players().notify(renter, m().raw("renew.warning")
                        .replace("<left>", Text.duration(left))
                        .replace("<price>", plugin.economy().format(plugin.zones().price(room))));
            }
        }
        plugin.reception().purgeExpired();
    }
}
