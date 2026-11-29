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
        "这是 Dominion 的配置文件。",
        "更多信息请参阅文档。",
        "https://dominion.lunadeer.cn/en/notes/doc/owner/config-ref/overview/",
        "",
        "如需控制玩家的权限，请参阅 limitations 限制配置文件。",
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

    @Comments("请勿修改此值。")
    public static int version = 5;  // <<<<<< When you change the configuration, you should increment this value.

    @Comments("数据库设置。")
    public static Database database = new Database();

    public static class Database extends ConfigurationPart {
        @Comments("支持的类型：sqlite、mysql、mariadb、pgsql")
        public String type = "sqlite";

        @Comments("数据库主机地址。")
        public String host = "localhost";

        @Comments("数据库端口。")
        public String port = "3306";

        @Comments("数据库名称。")
        public String database = "dominion";

        @Comments("数据库用户名。")
        public String username = "dominion";

        @Comments("数据库密码。")
        public String password = "dominion";

        @Comments({"数据库连接池大小。",})
        public int connectionPoolSize = 10;
    }

    @Comments({
            "多服务器设置。",
            "如果你有多个通过 BungeeCord 代理的服务器，可以配置并启用此项。",
            "玩家可以跨服务器管理/传送领地。",
            "sqlite 类型的数据库不支持多服务器模式。",
            "已有数据的迁移方式请参阅文档。",
            "https://dominion.lunadeer.cn/notes/doc/owner/other/multi-server/"
    })
    public static MultiServer multiServer = new MultiServer();

    public static class MultiServer extends ConfigurationPart {
        @Comments("启用多服务器模式。")
        public boolean enable = false;
        @Comments({
                "本服务器的名称。",
                "应与 BC（Velocity）中配置的名称一致。"
        })
        public String serverName = "server";
        @Comments({
                "本服务器的 ID，必须在所有服务器中唯一。",
                "必须是正整数，> 0。",
                "数据库中存在数据后请勿修改此项。"
        })
        public int serverId = 1;
    }

    @Comments("插件语言，其他语言文件见 plugins/Dominion/languages 文件夹。")
    public static String language = "zh_cn";

    @Comments({
            "玩家自动圈地范围的水平半径（单位：区块）。",
            "设为 1 会以玩家为中心创建 3x3 区块的领地；设为 -1 禁用自动圈地。",
            "领地始终覆盖整个世界高度，Y 轴不可调整。"
    })
    public static int autoCreateRadius = 1;

    @Comments({
            "若玩家超过此天数未登录，其领地将被自动清理。",
            "设为 -1 禁用。"
    })
    public static int autoCleanAfterDays = -1;

    @Comments("禁止玩家在出生点周围创建领地。")
    public static int serverSpawnProtectionRadius = 10;

    @Comments("两个领地之间的最小间距。")
    public static int minimumDominionDistance = 0;

    @Comments("用于选择创建领地位置的工具。")
    public static String selectTool = "ARROW";

    @Comments("用于查看点击领地信息的工具。")
    public static String infoTool = "STRING";

    @Comments("插件消息设置。")
    public static PluginMessage pluginMessage = new PluginMessage();

    public static class PluginMessage extends ConfigurationPart {
        @Comments({
                "玩家进入/离开领地时的默认消息。",
                "变量：{OWNER} - 领地所有者，{DOM} - 领地名称。"
        })
        public String defaultEnterMessage = "&3{OWNER}: 欢迎来到 {DOM}！";
        public String defaultLeaveMessage = "&3{OWNER}: 离开了 {DOM}...";
        @Comments({
                "消息显示的位置。",
                "支持的类型：BOSS_BAR、ACTION_BAR、TITLE、SUBTITLE、CHAT"
        })
        public String noPermissionDisplayPlace = "ACTION_BAR";
        public String enterLeaveDisplayPlace = "ACTION_BAR";
        @Comments({
                "玩家进入领地时播放的音效，留空则禁用。",
                "使用带命名空间的音效键，例如 minecraft:block.note_block.pling"
        })
        public String enterSound = "minecraft:block.note_block.pling";
        @Comments("玩家离开领地时播放的音效，留空则禁用。")
        public String leaveSound = "minecraft:block.note_block.bass";
        @Comments("进入/离开音效的音量与音调。")
        public double enterLeaveSoundVolume = 0.7;
        public double enterLeaveSoundPitch = 1.3;
    }

    @Comments("边界显示效果设置。")
    public static BorderDisplay borderDisplay = new BorderDisplay();

    public static class BorderDisplay extends ConfigurationPart {
        @Comments({
                "用于区域边界显示的方块材质（创建/编辑领地时）。",
                "必须是有效的 Bukkit 材质名称，例如 WHITE_STAINED_GLASS、LIGHT_BLUE_STAINED_GLASS、GLASS、ICE 等。"
        })
        public String borderBlockMaterial = "WHITE_STAINED_GLASS";

        @Comments({
                "边界穿越效果使用的粒子类型（玩家穿过领地边界时）。",
                "必须是有效的 Bukkit 粒子名称，例如 END_ROD、CLOUD、SNOWFLAKE、BUBBLE、DRIPPING_WATER 等。",
                "使用 DUST 可显示与领地颜色匹配的彩色粒子。"
        })
        public String crossingParticleType = "END_ROD";

        @Comments({
                "穿越粒子相对于玩家渲染的显示距离（单位：方块）。",
                "仅绘制玩家附近的水平轮廓，不会显示垂直边线。"
        })
        public int crossingParticleRange = 24;

        @Comments({
            "穿越效果每单位方块可见边长的粒子数量。",
            "在上述范围内，每段边线会以一次批量 spawnParticle 调用渲染。",
            "默认 8，推荐范围：1 - 16。"
        })
        public double boundaryParticlesPerEdgeBlock = 8.0;

        @Comments({
                "玩家穿越边界时显示的个人框线高度（单位：方块）。",
                "默认 15，框线以玩家当前高度为中心。"
        })
        public double crossingFrameHeight = 15.0;

        @Comments({
                "沿穿越边界绘制的个人框线长度（单位：方块）。",
                "默认 15。"
        })
        public double crossingFrameLength = 15.0;

        @Comments("当 crossingParticleType 为 DUST 或 REDSTONE 时使用的粒子大小。")
        public double crossingParticleDustSize = 1.0;

        @Comments({
                "创建/调整领地预览的绘制次数。",
                "默认 13。"
        })
        public int previewFrames = 13;

        @Comments("两帧预览之间的间隔刻数，默认 10（半秒）。")
        public long previewIntervalTicks = 10L;

        @Comments("创建（金色）与收缩（红色）预览使用的粒子大小。")
        public double previewParticleSize = 1.6;
    }

    @Comments("玩家是否可以将 Residence 数据迁移到 Dominion。")
    public static boolean residenceMigration = false;

    @Comments("拥有 dominion.admin 权限的玩家是否可以绕过领地限制。")
    public static boolean adminBypass = true;

    @Comments("箱子 UI 主菜单的服务器菜单按钮所执行的命令。")
    public static String serverMenuCommand = "cd";

    @Comments({
            "启动时无法初始化数据库时的处理方式。",
            "shutdown - 关闭整个服务器，因为没有数据库就无法保护领地。",
            "disable  - 仅禁用本插件，服务器继续运行。"
    })
    public static String databaseFailureAction = "shutdown";

    @Comments({
            "内置的领地保护监听器。",
            "enable - 注册方块、交互、爆炸与实体保护。",
            "strict-validation - 缺少必需的保护监听器时禁用插件。"
    })
    public static Protection protection = new Protection();

    public static class Protection extends ConfigurationPart {
        public boolean enable = true;
        public boolean strictValidation = true;
    }

    @Comments("外部链接设置。")
    public static ExternalLinks externalLinks = new ExternalLinks();

    public static class ExternalLinks extends ConfigurationPart {
        public String commandHelp = "";
        public String documentation = "https://dominion.lunadeer.cn/notes/doc/player/";
    }

    @Comments("拥有这些权限节点的玩家不会受到领地的飞行限制。")
    public static List<String> flyPermissionNodes = List.of("essentials.fly", "cmi.command.fly", "domfly.use");

    @Comments("通过互联网检查更新。")
    public static boolean checkUpdate = true;

    @Comments("调试模式，反馈 Bug 时请开启。")
    public static boolean debug = false;

    @Comments("性能记录器，除非在调试，否则请勿开启。")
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
