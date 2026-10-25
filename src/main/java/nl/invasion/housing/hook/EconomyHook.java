package nl.invasion.housing.hook;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

public final class EconomyHook {

    private Economy economy;

    public boolean setup() {
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        economy = rsp.getProvider();
        return true;
    }

    public boolean ready() {
        if (economy == null) setup();
        return economy != null;
    }

    public boolean has(OfflinePlayer p, double amount) {
        return amount <= 0 || (ready() && economy.has(p, amount));
    }

    public boolean withdraw(OfflinePlayer p, double amount) {
        if (amount <= 0) return true;
        return ready() && economy.has(p, amount) && economy.withdrawPlayer(p, amount).transactionSuccess();
    }

    public void deposit(OfflinePlayer p, double amount) {
        if (amount > 0 && ready()) economy.depositPlayer(p, amount);
    }

    public double balance(OfflinePlayer p) {
        return ready() ? economy.getBalance(p) : 0;
    }

    public String format(double amount) {
        if (ready()) return economy.format(amount);
        return String.format("€%.2f", amount);
    }
}
