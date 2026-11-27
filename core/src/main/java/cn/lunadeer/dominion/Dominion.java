package cn.lunadeer.dominion;

import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.economy.EconomyLedger;
import cn.lunadeer.dominion.events.EventsRegister;
import cn.lunadeer.dominion.managers.HooksManager;
import cn.lunadeer.dominion.managers.MultiServerManager;
import cn.lunadeer.dominion.managers.PlayerSkinRefreshManager;
import cn.lunadeer.dominion.managers.TeleportManager;
import cn.lunadeer.dominion.misc.InitCommands;
import cn.lunadeer.dominion.misc.Others;
import cn.lunadeer.dominion.protection.ProtectionIntegrity;
import cn.lunadeer.dominion.uis.DominionUi;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.VaultConnect.VaultConnect;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.XVersionManager;
import cn.lunadeer.dominion.utils.holograme.HoloManager;
import cn.lunadeer.dominion.nms.NMSManager;
import cn.lunadeer.dominion.utils.bStatsMetrics;
import cn.lunadeer.dominion.utils.command.CommandManager;
import cn.lunadeer.dominion.utils.configuration.ConfigurationPart;
import cn.lunadeer.dominion.utils.PlayerSkinProfileFactory;
import cn.lunadeer.dominion.utils.chestui.ChestUiManager;
import cn.lunadeer.dominion.storage.DatabaseManager;
import cn.lunadeer.dominion.storage.repository.PlayerRepository;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class Dominion extends JavaPlugin {

    /** How long shutdown waits for accepted database work before closing the pool. */
    private static final long SHUTDOWN_DRAIN_TIMEOUT_MILLIS = 5000L;

    public static class DominionText extends ConfigurationPart {
        public String loadingConfig = "Loading Configurations...";
        public String pluginEnabled = "Plugin Enabled!";
        public String pluginVersion = "Plugin Version: {0}";
        public String notificationPrefix = "&6[&ehcdom&6]&f";
    }

    @Override
    public void onLoad() {
        HooksManager.onLoad(this);
    }

    @Override
    public void onEnable() {
        // Plugin startup logic
        instance = this;
        new Notification(this);
        new XLogger(this);
        new Scheduler(this);

        // ASCII banner
        XLogger.info(" ___  ___   ________   ________   ________   _____ ______      ");
        XLogger.info("|\\  \\|\\  \\ |\\   ____\\ |\\   ___ \\ |\\   __  \\ |\\   _ \\  _   \\    ");
        XLogger.info(" \\ \\  \\\\\\  \\\\ \\  \\___| \\ \\  \\_|\\ \\\\ \\  \\|\\  \\\\ \\  \\\\\\__\\ \\  \\   ");
        XLogger.info("  \\ \\   __  \\\\ \\  \\     \\ \\  \\ \\\\ \\\\ \\  \\\\\\  \\\\ \\  \\\\|__| \\  \\  ");
        XLogger.info("   \\ \\  \\ \\  \\\\ \\  \\____ \\ \\  \\_\\\\ \\\\ \\  \\\\\\  \\\\ \\  \\    \\ \\  \\ ");
        XLogger.info("    \\ \\__\\ \\__\\\\ \\_______\\\\ \\_______\\\\ \\_______\\\\ \\__\\    \\ \\__\\");
        XLogger.info("     \\|__|\\|__| \\|_______| \\|_______| \\|_______| \\|__|     \\|__|");
        XLogger.info(" ");
        XLogger.info(Language.dominionText.pluginVersion, this.getDescription().getVersion());

        CommandSender console = instance.getServer().getConsoleSender();
        try {
            XLogger.info(Language.dominionText.loadingConfig);
            Configuration.loadSettings(console);
        } catch (Exception e) {
            // A broken configuration or language file is local to this plugin: disable it
            // instead of taking the whole server down.
            XLogger.error(e);
            XLogger.error("hcdom disabled: settings could not be loaded. Fix config.yml / language files and restart.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        try {
            Configuration.connectDatabase(console);
        } catch (Exception e) {
            XLogger.error(e);
            if ("disable".equalsIgnoreCase(Configuration.databaseFailureAction)) {
                XLogger.error("hcdom disabled: the database is unavailable and database-failure-action is 'disable'.");
                Bukkit.getPluginManager().disablePlugin(this);
            } else {
                XLogger.error("Shutting down the server: the database is unavailable and database-failure-action is 'shutdown'.");
                Bukkit.getServer().shutdown();
            }
            return;
        }
        Notification.instance.setPrefix(Language.dominionText.notificationPrefix);
        XVersionManager.VERSION = XVersionManager.GetVersion(this);
        NMSManager.initialize();

        new VaultConnect(this);
        new MultiServerManager(this);
        new TeleportManager(this);
        new CacheManager();
        // Money that never reached a terminal state is reported, never retried automatically.
        EconomyLedger.reportUnsettled();
        new PlayerSkinRefreshManager();
        ChestUiManager.setHeadProfileProvider(PlayerSkinProfileFactory::create);
        new DominionInterface();
        new HooksManager(this);

        new EventsRegister(this);
        if (Configuration.protection.enable) {
            List<String> missingProtections = ProtectionIntegrity.missing(this);
            if (missingProtections.isEmpty()) {
                XLogger.info("Protection listeners active: blocks, interactions, explosions, entities.");
            } else {
                XLogger.error("Protection listeners are not registered: {0}", String.join(", ", missingProtections));
                if (Configuration.protection.strictValidation) {
                    XLogger.error("hcdom disabled: protection would be incomplete (protection.strict-validation=true).");
                    Bukkit.getPluginManager().disablePlugin(this);
                    return;
                }
            }
        }
        try {
            DominionUi.initialize(this);
        } catch (Exception e) {
            XLogger.error(e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        new InitCommands();
        CommandManager commandManager = new CommandManager(this, "hcdom", (sender) -> {
            if (sender instanceof Player player) {
                DominionUi.openMain(player);
            } else {
                CommandManager.getInstance().helpCommand.run(sender, new String[]{"help", "1"});
            }
        });

        bStatsMetrics metrics = new bStatsMetrics(this, 21445);
        metrics.addCustomChart(new bStatsMetrics.SimplePie("database", () -> Configuration.database.type));
        metrics.addCustomChart(new bStatsMetrics.SingleLineChart("dominion_count", () -> CacheManager.instance.dominionCount()));
        metrics.addCustomChart(new bStatsMetrics.SingleLineChart("group_count", () -> CacheManager.instance.groupCount()));
        metrics.addCustomChart(new bStatsMetrics.SingleLineChart("member_count", () -> CacheManager.instance.memberCount()));

        XLogger.info(Language.dominionText.pluginEnabled);

        Others.autoClean();
    }

    @Override
    public void onDisable() {
        // Stop accepting new work first: cancelled tasks and drained operations must not be
        // followed by a database write that reopens the pool after it was closed.
        Scheduler.cancelAll();
        HoloManager.instance().removeAll(); // Clean up hologram display entities
        try {
            NMSManager.instance().shutdown();
        } catch (IllegalStateException ignored) {
        }
        PlayerSkinRefreshManager.shutdownInstance();
        if (DatabaseManager.instance != null) {
            DatabaseManager.instance.beginDrain();
            if (!DatabaseManager.instance.awaitQuiescence(SHUTDOWN_DRAIN_TIMEOUT_MILLIS)) {
                XLogger.warn("Shutting down with unfinished database operations; they may need manual review.");
            }
            DatabaseManager.instance.close();
        }
    }

    public static Dominion instance;
    public static Map<UUID, Map<Integer, Location>> pointsSelect = new java.util.concurrent.ConcurrentHashMap<>();

    public static String defaultPermission = "hcdom.default";
    public static String adminPermission = "hcdom.admin";
}
