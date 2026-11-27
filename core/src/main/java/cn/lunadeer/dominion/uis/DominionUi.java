package cn.lunadeer.dominion.uis;

import cn.lunadeer.dominion.uis.chest.DominionChestUi;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Entry point for the plugin's user interface.
 */
public final class DominionUi {

    private DominionUi() {
    }

    public static void initialize(JavaPlugin plugin) throws Exception {
        DominionChestUi.initialize(plugin);
    }

    public static void openMain(Player player) {
        DominionChestUi.openMain(player);
    }

    public static void openChest(Player player) {
        DominionChestUi.openMain(player);
    }

    public static void reload() {
        DominionChestUi.reload();
    }
}
