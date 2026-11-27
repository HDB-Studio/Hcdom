package cn.lunadeer.dominion.utils.VaultConnect;

import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;

public interface VaultInterface {

    public boolean init(JavaPlugin plugin);

    public String currencyNamePlural();


    public String currencyNameSingular();

    /**
     * Withdraws money from a player.
     *
     * @return {@code true} only when the economy provider confirmed the transaction
     */
    public boolean withdrawPlayer(OfflinePlayer player, double amount);

    /**
     * Deposits money to a player.
     *
     * @return {@code true} only when the economy provider confirmed the transaction
     */
    public boolean depositPlayer(OfflinePlayer player, double amount);

    public double getBalance(OfflinePlayer player);

}
