package cn.lunadeer.dominion.configuration;

import cn.lunadeer.dominion.Dominion;
import cn.lunadeer.dominion.utils.MessageDisplay;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.configuration.*;
import cn.lunadeer.dominion.storage.DatabaseManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.util.*;

import static cn.lunadeer.dominion.configuration.Language.loadLanguageFiles;

@Headers({
        "This is the configuration file of Dominion.",
        "For more information, please refer to the documentation.",
        "https://dominion.lunadeer.cn/en/notes/doc/owner/config-ref/overview/",
        "",
        "If you want to control player's privilege, please refer to the limitations configuration.",
})
public class Configuration extends ConfigurationFile {
    public static class ConfigurationText extends ConfigurationPart {
        public String loadingLanguage = "Loading language {0}...";
        public String loadLanguageFail = "Failed to load language {0} reason: {1}, using default zh_cn.";
        public String loadLanguageSuccess = "Successfully loaded language {0}.";

        public String loadingFlag = "Loading permission configuration...";
        public String loadFlagSuccess = "Successfully loaded permission configuration.";

        public String loadingLimitations = "Loading limitation configuration...";
        public String savingDefaultLimitation = "Because no limitation file found, saving default limitation file.";
        public String saveLimitationFail = "Failed to save limitation file: {0}";
        public String loadingLimitation = "Loading limitation file: {0}...";
        public String loadLimitationFail = "Failed to load limitation file: {0} reason: {1}";
        public String loadLimitations = "Successfully loaded {0} limitations: {1}.";

        public String loadConfiguration = "Successfully loaded configuration.";
        public String debugEnabled = "Debug mode enabled.";
        public String prepareDatabase = "Preparing database...";
        public String databaseConnected = "Database connected successfully.";

        public String multiServerSqlite = "Database with type sqlite is not supported in multi-server mode, disabled multi-server mode.";
        public String serverIdInvalid = "Server id must be positive integer (> 0), disabled multi-server mode.";
    }

    @HandleManually
    public static void loadPermissionConfiguration() throws IOException {
        PermissionConfiguration.load();
    }

    @Comments("Do not modify this value.")
    public static int version = 4;  // <<<<<< When you change the configuration, you should increment this value.

    @Comments("The settings of the database.")
    public static Database database = new Database();

    public static class Database extends ConfigurationPart {
        @Comments("Supported types: sqlite, mysql, mariadb, pgsql")
        public String type = "sqlite";

        @Comments("The host of the database.")
        public String host = "localhost";

        @Comments("The port of the database.")
        public String port = "3306";

        @Comments("The database name.")
        public String database = "dominion";

        @Comments("The username of the database.")
        public String username = "dominion";

        @Comments("The password of the database.")
        public String password = "dominion";

        @Comments({"The connection pool size of the database.",})
        public int connectionPoolSize = 10;
    }

    @Comments({
            "The settings of the multi server.",
            "If you have multiple servers proxied by BungeeCord, you can configure and enable this.",
            "Player can manage/teleport across multi-servers.",
            "Database with type sqlite is not supported in multi-server mode.",
            "For migration of existing data, please refer to the documentation.",
            "https://dominion.lunadeer.cn/notes/doc/owner/other/multi-server/"
    })
    public static MultiServer multiServer = new MultiServer();

    public static class MultiServer extends ConfigurationPart {
        @Comments("Enable multi server mode.")
        public boolean enable = false;
        @Comments({
                "The name of this server.",
                "This should be the same as configured in BC (Velocity)."
        })
        public String serverName = "server";
        @Comments({
                "The id of this server, must be unique among all servers.",
                "Must be positive integer. > 0",
                "DO NOT CHANGE THIS AFTER THERE ARE DATA IN THE DATABASE."
        })
        public int serverId = 1;
    }

    @Comments("Language of the plugin, see others in the plugins/Dominion/languages folder.")
    public static String language = "zh_cn";

    @Comments({
            "Horizontal radius (in chunks) of the automatic claim around the player.",
            "1 creates a 3x3 chunk grid centered on the player. -1 disables automatic claiming.",
            "Claims always span the full world height; the Y axis is not adjustable."
    })
    public static int autoCreateRadius = 1;

    @Comments({
            "If player don't login for this days, his dominion will be auto cleaned.",
            "Set to -1 to disable."
    })
    public static int autoCleanAfterDays = -1;

    @Comments("Prevent player from creating dominion around the spawn point.")
    public static int serverSpawnProtectionRadius = 10;

    @Comments("Minimum distance between two dominions.")
    public static int minimumDominionDistance = 0;

    @Comments("Tool used to select position for creating dominion.")
    public static String selectTool = "ARROW";

    @Comments("Tool used to show information of clicked dominion.")
    public static String infoTool = "STRING";

    @Comments("The settings of the plugin message.")
    public static PluginMessage pluginMessage = new PluginMessage();

    public static class PluginMessage extends ConfigurationPart {
        @Comments({
                "The default message when player enter/leave dominion.",
                "Variables: {OWNER} - owner of the dominion, {DOM} - name of the dominion."
        })
        public String defaultEnterMessage = "&3{OWNER}: 欢迎来到 {DOM}！";
        public String defaultLeaveMessage = "&3{OWNER}: 离开了 {DOM}...";
        @Comments({
                "Where to show the message.",
                "Supported types: BOSS_BAR, ACTION_BAR, TITLE, SUBTITLE, CHAT"
        })
        public String noPermissionDisplayPlace = "ACTION_BAR";
        public String enterLeaveDisplayPlace = "ACTION_BAR";
        @Comments({
                "Sound played when a player enters a dominion. Leave empty to disable.",
                "Use a namespaced sound key, e.g. minecraft:block.note_block.pling"
        })
        public String enterSound = "minecraft:block.note_block.pling";
        @Comments("Sound played when a player leaves a dominion. Leave empty to disable.")
        public String leaveSound = "minecraft:block.note_block.bass";
        @Comments("Volume and pitch of the enter/leave sounds.")
        public double enterLeaveSoundVolume = 0.7;
        public double enterLeaveSoundPitch = 1.3;
    }

    @Comments("The settings of the border display effect.")
    public static BorderDisplay borderDisplay = new BorderDisplay();

    public static class BorderDisplay extends ConfigurationPart {
        @Comments({
                "Block material used for area border display (when creating/editing dominions).",
                "Must be a valid Bukkit Material name, e.g. WHITE_STAINED_GLASS, LIGHT_BLUE_STAINED_GLASS, GLASS, ICE, etc."
        })
        public String borderBlockMaterial = "WHITE_STAINED_GLASS";

        @Comments({
                "Particle type used for border crossing effect (when player crosses dominion border).",
                "Must be a valid Bukkit Particle name, e.g. END_ROD, CLOUD, SNOWFLAKE, BUBBLE, DRIPPING_WATER, etc.",
                "Use DUST for colored particles matching the dominion's color."
        })
        public String crossingParticleType = "END_ROD";

        @Comments({
                "How far (in blocks) from the player the crossing particles are rendered.",
                "Only the horizontal outline near the player is drawn; the vertical edges are never shown."
        })
        public int crossingParticleRange = 24;

        @Comments({
            "Number of particles per unit block of visible edge length for the crossing effect.",
            "Within the range above, each edge segment is rendered as one bulk spawnParticle call.",
            "Default 8. Recommended range: 1 - 16."
        })
        public double boundaryParticlesPerEdgeBlock = 8.0;

        @Comments({
                "Height (in blocks) of the personal frame shown when a player crosses a border.",
                "Default 15. The frame is centred on the player's current height."
        })
        public double crossingFrameHeight = 15.0;

        @Comments({
                "Length (in blocks) of the personal frame drawn along the crossed border.",
                "Default 15."
        })
        public double crossingFrameLength = 15.0;

        @Comments("Dust size used when crossingParticleType is DUST or REDSTONE.")
        public double crossingParticleDustSize = 1.0;

        @Comments({
                "How many times the creation / resize preview is drawn.",
                "Default 13."
        })
        public int previewFrames = 13;

        @Comments("Ticks between two preview frames. Default 10 (half a second).")
        public long previewIntervalTicks = 10L;

        @Comments("Dust size used for the creation (gold) and contraction (red) preview.")
        public double previewParticleSize = 1.6;
    }

    @Comments("Weather the player can migrate residence data to dominion.")
    public static boolean residenceMigration = false;

    @Comments("Weather the player have dominion.admin permission can bypass the dominion limitation.")
    public static boolean adminBypass = true;

    @Comments("Command executed by the server-menu button of the chest UI main menu.")
    public static String serverMenuCommand = "cd";

    @Comments({
            "What to do when the database cannot be initialised at startup.",
            "shutdown - stop the whole server, because land cannot be protected without the database.",
            "disable  - disable only this plugin and keep the server online."
    })
    public static String databaseFailureAction = "shutdown";

    @Comments({
            "Built-in land protection listeners.",
            "enable - register the block, interaction, explosion and entity protections.",
            "strict-validation - disable the plugin when a required protection listener is missing."
    })
    public static Protection protection = new Protection();

    public static class Protection extends ConfigurationPart {
        public boolean enable = true;
        public boolean strictValidation = true;
    }

    @Comments("The settings of the external link.")
    public static ExternalLinks externalLinks = new ExternalLinks();

    public static class ExternalLinks extends ConfigurationPart {
        public String commandHelp = "";
        public String documentation = "https://dominion.lunadeer.cn/notes/doc/player/";
    }

    @Comments("Player with these permission nodes won't be affected by dominion's fly limitation.")
    public static List<String> flyPermissionNodes = List.of("essentials.fly", "cmi.command.fly", "domfly.use");

    @Comments("Check for updates by internet.")
    public static boolean checkUpdate = true;

    @Comments("Debug mode, if report bugs turn this on.")
    public static boolean debug = false;

    @Comments("Performance recorder, don't open this unless you are debugging.")
    public static boolean timer = false;

    @PostProcess
    public static void checkConfigurationParams() {
        if (database.type.equalsIgnoreCase("sqlite") && multiServer.enable) {
            XLogger.error(Language.configurationText.multiServerSqlite);
            multiServer.enable = false;
        }

        if (multiServer.serverId <= 0) {
            XLogger.error(Language.configurationText.serverIdInvalid);
            multiServer.enable = false;
        }

        if (autoCreateRadius < 0 && autoCreateRadius != -1) {
            autoCreateRadius = -1;
        }

        if (autoCleanAfterDays < 0 && autoCleanAfterDays != -1) {
            autoCleanAfterDays = -1;
        }

        if (Material.matchMaterial(selectTool) == null) {
            XLogger.warn("Invalid select tool: {0}", selectTool);
            selectTool = "ARROW";
        }

        if (Material.matchMaterial(infoTool) == null) {
            XLogger.warn("Invalid info tool: {0}", infoTool);
            infoTool = "STRING";
        }

        try {
            MessageDisplay.Place.valueOf(pluginMessage.noPermissionDisplayPlace.toUpperCase());
        } catch (IllegalArgumentException e) {
            XLogger.warn("Invalid no permission display place: {0}", pluginMessage.noPermissionDisplayPlace);
            pluginMessage.noPermissionDisplayPlace = "ACTION_BAR";
        }

        try {
            MessageDisplay.Place.valueOf(pluginMessage.enterLeaveDisplayPlace);
        } catch (IllegalArgumentException e) {
            XLogger.warn("Invalid enter leave display place: {0}", pluginMessage.enterLeaveDisplayPlace);
            pluginMessage.enterLeaveDisplayPlace = "ACTION_BAR";
        }

    }

    @HandleManually
    public static Map<String, Limitation> limitations = new HashMap<>();

    @PostProcess
    public static void loadLimitations() {
        XLogger.info(Language.configurationText.loadingLimitations);
        File folder = new File(Dominion.instance.getDataFolder(), "limitations");
        if (!folder.exists()) {
            boolean re = folder.mkdirs();
        }
        File[] files = folder.listFiles();
        if (files == null) {
            return;
        }
        if (files.length == 0) {
            try {
                XLogger.info(Language.configurationText.savingDefaultLimitation);
                Limitation limitation = (Limitation) ConfigurationManager.saveDefault(
                        Limitation.class, new File(folder, "default.yml"));
                limitations.put("default", limitation);
            } catch (Exception e) {
                XLogger.warn(Language.configurationText.saveLimitationFail, e.getMessage());
            }
            return;
        }
        for (File file : files) {
            try {
                XLogger.info(Language.configurationText.loadingLimitation, file.getName());
                ConfigurationFile limitationFile = ConfigurationManager.load(Limitation.class, file, "version");
                Limitation limitation = (Limitation) limitationFile;
                limitations.put(file.getName().replace(".yml", ""), limitation);
            } catch (Exception e) {
                XLogger.warn(Language.configurationText.loadLimitationFail, file.getName(), e.getMessage());
            }
        }
        if (!limitations.containsKey("default")) {  // guarantee the default limitation
            try {
                Limitation limitation = (Limitation) ConfigurationManager.saveDefault(
                        Limitation.class, new File(folder, "default.yml"));
                limitations.put("default", limitation);
            } catch (Exception e) {
                XLogger.warn(Language.configurationText.saveLimitationFail, e.getMessage());
            }
        }
        XLogger.info(Language.configurationText.loadLimitations, limitations.size(), String.join(", ", limitations.keySet()));
        // Register permissions for limitations
        for (Map.Entry<String, Limitation> entry : limitations.entrySet()) {
            String permission = "dominion.limitation." + entry.getKey();
            if (Bukkit.getPluginManager().getPermission(permission) == null) {
                Bukkit.getPluginManager().addPermission(new Permission(permission));
            }
            String permissionGroup = "group." + entry.getKey();
            if (Bukkit.getPluginManager().getPermission(permissionGroup) == null) {
                Bukkit.getPluginManager().addPermission(new Permission(permissionGroup));
            }
        }
    }

    @PostProcess
    public void setDebug() {
        XLogger.setDebug(debug);
        if (debug) {
            XLogger.warn(Language.configurationText.debugEnabled);
        }
    }

    /**
     * Gets the limitation for a player based on their permissions.
     * If the player has multiple limitations, the one with the lowest priority is returned.
     *
     * @param player the player whose limitation is to be retrieved, or null to get the default limitation
     * @return the limitation for the player, or the default limitation if the player is null or has no specific limitations
     */
    public static @NotNull Limitation getPlayerLimitation(@Nullable Player player) {
        if (player == null) {
            return limitations.get("default");
        }
        List<Limitation> playerLimitations = new ArrayList<>();
        for (String group : limitations.keySet()) {
            if (group.equals("default")) {
                continue;
            }
            if (player.hasPermission("group." + group) || player.hasPermission("dominion.limitation." + group)) {
                playerLimitations.add(limitations.get(group));
            }
        }
        if (playerLimitations.isEmpty()) {
            return limitations.get("default");
        } else {
            playerLimitations.sort(Comparator.comparingInt(o -> o.priority));
            return playerLimitations.get(playerLimitations.size() - 1);
        }
    }

    private static void handleLegacyConfiguration() {
        File dataFolder = Dominion.instance.getDataFolder();
        File legacyGroupsFolder = new File(dataFolder, "groups");
        if (!legacyGroupsFolder.exists()) {
            return;
        }
        File legacyFolder = new File(dataFolder, "legacy");
        if (!legacyFolder.exists()) {
            legacyFolder.mkdirs();
        }
        moveFilesToFolder(legacyGroupsFolder, new File(legacyFolder, "groups"));
        new File(dataFolder, "config.yml").renameTo(new File(legacyFolder, "config.yml"));
        moveFilesToFolder(new File(dataFolder, "languages"), new File(legacyFolder, "languages"));
    }

    private static void moveFilesToFolder(File sourceFolder, File targetFolder) {
        if (!targetFolder.exists()) {
            targetFolder.mkdirs();
        }
        for (File file : Objects.requireNonNull(sourceFolder.listFiles())) {
            file.renameTo(new File(targetFolder, file.getName()));
        }
        sourceFolder.delete();
    }

    /**
     * Loads settings and then connects the database.
     * <p>
     * Startup uses {@link #loadSettings(CommandSender)} and {@link #connectDatabase(CommandSender)}
     * separately so a broken configuration does not have to be treated as a database failure.
     *
     * @param sender the receiver of progress messages
     * @throws Exception if either phase fails
     */
    public static void loadConfigurationAndDatabase(CommandSender sender) throws Exception {
        loadSettings(sender);
        connectDatabase(sender);
    }

    /**
     * Loads configuration, language, flags and world-wide settings. Does not touch the database.
     *
     * @param sender the receiver of progress messages
     * @throws Exception if a settings file cannot be loaded
     */
    public static void loadSettings(CommandSender sender) throws Exception {
        handleLegacyConfiguration();
        // configuration
        ConfigurationManager.load(Configuration.class, new File(Dominion.instance.getDataFolder(), "config.yml"), "version");
        Notification.info(sender != null ? sender : Dominion.instance.getServer().getConsoleSender()
                , Language.configurationText.loadConfiguration);
        // language
        loadLanguageFiles(sender, Dominion.instance, Configuration.language);
        // permissions (permissions.yml is the only permission configuration source)
        loadPermissionConfiguration();
        // world-wide
        WorldWide.load(sender != null ? sender : Dominion.instance.getServer().getConsoleSender(), Dominion.instance);
    }

    /**
     * Creates or refreshes the database connection and runs migrations.
     *
     * @param sender the receiver of progress messages
     * @throws Exception if the database cannot be reached or migrated
     */
    public static void connectDatabase(CommandSender sender) throws Exception {
        // database
        Notification.info(sender != null ? sender : Dominion.instance.getServer().getConsoleSender()
                , Language.configurationText.prepareDatabase);
        if (DatabaseManager.instance == null) {
            new DatabaseManager(Dominion.instance,
                    Configuration.database.type,
                    Configuration.database.host,
                    Configuration.database.port,
                    Configuration.database.database,
                    Configuration.database.username,
                    Configuration.database.password
            );
        } else {
            DatabaseManager.instance.set(
                    Configuration.database.type,
                    Configuration.database.host,
                    Configuration.database.port,
                    Configuration.database.database,
                    Configuration.database.username,
                    Configuration.database.password,
                    Configuration.database.connectionPoolSize
            );
        }
        DatabaseManager.instance.reconnect();
        Notification.info(sender != null ? sender : Dominion.instance.getServer().getConsoleSender()
                , Language.configurationText.databaseConnected);
        DatabaseManager.instance.migrate();
    }
}
