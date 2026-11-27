package cn.lunadeer.dominion.utils.VaultConnect;

import cn.lunadeer.dominion.utils.XLogger;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public class Vault implements VaultInterface {

    private Economy econ = null;

    @Override
    public boolean init(JavaPlugin plugin) {
        RegisteredServiceProvider<Economy> rsp = plugin.getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            econ = rsp.getProvider();
            return true;
        }
        XLogger.error("Vault not available.");
        return false;
    }

    @Override
    public String currencyNamePlural() {
        return econ.currencyNamePlural();
    }

    @Override
    public String currencyNameSingular() {
        return econ.currencyNameSingular();
    }

    @Override
    public boolean withdrawPlayer(OfflinePlayer player, double amount) {
        return econ.withdrawPlayer(player, amount).transactionSuccess();
    }

    @Override
    public boolean depositPlayer(OfflinePlayer player, double amount) {
        return econ.depositPlayer(player, amount).transactionSuccess();
    }

    @Override
    public double getBalance(OfflinePlayer player) {
        return econ.getBalance(player);
    }
}
