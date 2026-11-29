package cn.lunadeer.dominion.commands;

import cn.lunadeer.dominion.Dominion;
import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.configuration.permission.PermissionConfigLoader;
import cn.lunadeer.dominion.configuration.permission.PermissionNodeService;
import cn.lunadeer.dominion.configuration.permission.PermissionYamlEditor;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.command.Argument;
import cn.lunadeer.dominion.utils.command.Option;
import cn.lunadeer.dominion.utils.command.SecondaryCommand;
import cn.lunadeer.dominion.utils.configuration.ConfigurationPart;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static cn.lunadeer.dominion.Dominion.adminPermission;

/**
 * Operator command for inspecting and overriding permission switches.
 * <p>
 * Node ids are exactly the {@code 配置项} values shown in the OP permission menu
 * ({@link Flag#getFlagName()}).
 */
public class PermissionNodeCommand {

    public static class PermissionNodeCommandText extends ConfigurationPart {
        public String commandDescription = "Inspect or override permission switches.";
        public String usage = "Usage: /hcdom pnode info <node> | set <node> <enabled|default> <true|false> | force <node> <true|false> confirm | stats";
        public String example = "Example: /hcdom pnode set wind_charge_launch default true";
        public String infoFormat = "&e{0} &fopen=&a{1} &fdefault=&b{2} &7{3}/{4} &7line {5}";
        public String statsFormat = "Nodes {0}: visible {1} / hidden {2} (environment {3}/{4}, privilege {5}/{6})";
        public String unknownNode = "Unknown node: {0}. Try: {1}";
        public String notDeclared = "{0} is not declared in permissions.yml; set/force is unavailable.";
        public String unknownField = "Field must be enabled or default.";
        public String invalidValue = "Value must be true or false.";
        public String unchanged = "{0}.{1} is already {2}.";
        public String setSuccess = "Updated {0}.{1}: {2} -> {3}";
        public String enabledWarning = "Warning: enabled=false hides this switch and removes its restriction.";
        public String confirmRequired = "This rewrites every dominion, template, member, group and world default. Append confirm to proceed.";
        public String adminWarning = "Warning: forcing the admin switch changes administrator privileges everywhere.";
        public String forceStarted = "Forcing {0}={1} ...";
        public String forceSuccess = "Forced {0}={1}: dominion={2} member={3} group={4} template={5} world={6}";
        public String forceNoChange = "{0} is already {1} everywhere; nothing changed.";
        public String forcePartial = "Database updated, but world-wide files failed: {0}";
        public String failed = "Operation failed: {0}";
    }

    private static class NodeArgument extends Argument {
        NodeArgument() {
            super("node_id", false, (sender, preArguments) -> PermissionNodeService.completableNodes(
                    preArguments.length == 0 ? "" : preArguments[preArguments.length - 1]));
        }
    }

    private static class FieldOrValueArgument extends Argument {
        FieldOrValueArgument() {
            super("field_or_value", false, (sender, preArguments) -> isForce(preArguments)
                    ? List.of("true", "false")
                    : List.of("enabled", "default"));
        }
    }

    private static class ValueOrConfirmArgument extends Argument {
        ValueOrConfirmArgument() {
            super("value_or_confirm", false, (sender, preArguments) -> isForce(preArguments)
                    ? List.of("confirm")
                    : List.of("true", "false"));
        }
    }

    private static boolean isForce(String... preArguments) {
        return preArguments.length > 0 && "force".equalsIgnoreCase(preArguments[0]);
    }

    public static SecondaryCommand pnode = new SecondaryCommand("pnode", List.of(
            new Option(List.of("info", "set", "force", "stats")),
            new NodeArgument(),
            new FieldOrValueArgument(),
            new ValueOrConfirmArgument()
    ), Language.permissionNodeCommandText.commandDescription) {
        @Override
        public void executeHandler(CommandSender sender) {
            String action = getArgumentValue(0);
            switch (action) {
                case "info" -> showInfo(sender, getArgumentValue(1));
                case "set" -> update(sender, getArgumentValue(1), getArgumentValue(2), getArgumentValue(3));
                case "force" -> force(sender, getArgumentValue(1), getArgumentValue(2), getArgumentValue(3));
                case "stats" -> showStats(sender);
                default -> Notification.warn(sender, Language.permissionNodeCommandText.usage);
            }
        }
    }.needPermission(adminPermission).register();

    private static void showInfo(CommandSender sender, String node) {
        Flag flag = resolveOrWarn(sender, node);
        if (flag == null) return;
        PermissionNodeService.NodeInfo info = PermissionNodeService.info(flag);
        Notification.info(sender, Language.permissionNodeCommandText.infoFormat,
                flag.getFlagName(),
                flag.getEnable() ? "true" : "false",
                flag.getDefaultValue() ? "true" : "false",
                info.category(),
                info.groupId(),
                info.range() == null ? "-" : info.range().display());
        if (!info.declaredInConfig()) {
            Notification.warn(sender, Language.permissionNodeCommandText.notDeclared, flag.getFlagName());
        }
    }

    private static void showStats(CommandSender sender) {
        PermissionNodeService.Stats stats = PermissionNodeService.stats();
        Notification.info(sender, Language.permissionNodeCommandText.statsFormat,
                stats.total(), stats.visible(), stats.hidden(),
                stats.environmentTotal(), stats.environmentHidden(),
                stats.privilegeTotal(), stats.privilegeHidden());
    }

    private static void update(CommandSender sender, String node, String fieldText, String valueText) {
        Flag flag = resolveOrWarn(sender, node);
        if (flag == null) return;
        PermissionNodeService.NodeInfo info = PermissionNodeService.info(flag);
        if (!info.declaredInConfig()) {
            Notification.warn(sender, Language.permissionNodeCommandText.notDeclared, flag.getFlagName());
            return;
        }
        PermissionYamlEditor.Field field = PermissionYamlEditor.Field.parse(fieldText);
        if (field == null) {
            Notification.warn(sender, Language.permissionNodeCommandText.unknownField);
            warnUsage(sender);
            return;
        }
        Boolean value = parseBoolean(valueText);
        if (value == null) {
            Notification.warn(sender, Language.permissionNodeCommandText.invalidValue);
            warnUsage(sender);
            return;
        }
        boolean before = field == PermissionYamlEditor.Field.DEFAULT
                ? flag.getDefaultValue() : flag.getEnable();
        try {
            PermissionNodeService.apply(permissionsFile(), flag, field, value);
        } catch (Exception exception) {
            XLogger.error(exception);
            Notification.error(sender, Language.permissionNodeCommandText.failed, exception.getMessage());
            return;
        }
        if (before == value) {
            Notification.info(sender, Language.permissionNodeCommandText.unchanged,
                    flag.getFlagName(), field.key(), value);
        } else {
            Notification.info(sender, Language.permissionNodeCommandText.setSuccess,
                    flag.getFlagName(), field.key(), before, value);
        }
        if (field == PermissionYamlEditor.Field.ENABLED && !value) {
            Notification.warn(sender, Language.permissionNodeCommandText.enabledWarning);
        }
        PermissionNodeService.audit(operator(sender),
                "set " + flag.getFlagName() + "." + field.key() + " " + before + " -> " + value);
    }

    private static void force(CommandSender sender, String node, String valueText, String confirm) {
        Flag flag = resolveOrWarn(sender, node);
        if (flag == null) return;
        PermissionNodeService.NodeInfo info = PermissionNodeService.info(flag);
        if (!info.declaredInConfig()) {
            Notification.warn(sender, Language.permissionNodeCommandText.notDeclared, flag.getFlagName());
            return;
        }
        Boolean value = parseBoolean(valueText);
        if (value == null) {
            Notification.warn(sender, Language.permissionNodeCommandText.invalidValue);
            warnUsage(sender);
            return;
        }
        if (!"confirm".equalsIgnoreCase(confirm)) {
            Notification.warn(sender, Language.permissionNodeCommandText.confirmRequired);
            warnUsage(sender);
            return;
        }
        if (flag.equals(Flags.ADMIN)) {
            Notification.warn(sender, Language.permissionNodeCommandText.adminWarning);
        }
        Notification.info(sender, Language.permissionNodeCommandText.forceStarted, flag.getFlagName(), value);
        Path worldWideRoot = new File(Dominion.instance.getDataFolder(), "world-wide").toPath();
        Scheduler.runTaskAsync(() -> {
            PermissionNodeService.ForceResult rows;
            try {
                rows = PermissionNodeService.forceDatabase(flag, value);
            } catch (Exception exception) {
                XLogger.error(exception);
                Scheduler.runTask(() -> Notification.error(sender,
                        Language.permissionNodeCommandText.failed, exception.getMessage()));
                return;
            }
            // File I/O belongs on the async thread as well; only the cache reload and the
            // user feedback need the main thread.
            int worlds;
            try {
                worlds = PermissionNodeService.forceWorlds(worldWideRoot, flag, value);
            } catch (IOException exception) {
                XLogger.error(exception);
                Scheduler.runTask(() -> {
                    // The database rows are already updated; report the partial result instead
                    // of pretending nothing happened.
                    CacheManager.instance.reloadCache();
                    Notification.error(sender,
                            Language.permissionNodeCommandText.forcePartial, exception.getMessage());
                });
                return;
            }
            Scheduler.runTask(() -> reportForce(sender, flag, value, rows.withWorlds(worlds)));
        });
    }

    private static void reportForce(CommandSender sender, Flag flag, boolean value,
                                    PermissionNodeService.ForceResult result) {
        if ((result.dominion() > 0 || result.member() > 0 || result.group() > 0)
                && CacheManager.instance != null) {
            CacheManager.instance.reloadCache();
        }
        if (result.noChange()) {
            Notification.info(sender, Language.permissionNodeCommandText.forceNoChange,
                    flag.getFlagName(), value);
        } else {
            Notification.info(sender, Language.permissionNodeCommandText.forceSuccess,
                    flag.getFlagName(), value, result.dominion(), result.member(),
                    result.group(), result.template(), result.worlds());
        }
        PermissionNodeService.audit(operator(sender),
                "force " + flag.getFlagName() + "=" + value
                        + " dominion=" + result.dominion() + " member=" + result.member()
                        + " group=" + result.group() + " template=" + result.template()
                        + " world=" + result.worlds());
    }

    private static Flag resolveOrWarn(CommandSender sender, String node) {
        if (node == null || node.isBlank()) {
            warnUsage(sender);
            return null;
        }
        Flag flag = PermissionNodeService.resolve(node);
        if (flag != null) return flag;
        Notification.warn(sender, Language.permissionNodeCommandText.unknownNode,
                node,
                String.join(", ", PermissionNodeService.suggestions(node)));
        warnUsage(sender);
        return null;
    }

    private static void warnUsage(CommandSender sender) {
        Notification.warn(sender, Language.permissionNodeCommandText.usage);
        Notification.warn(sender, Language.permissionNodeCommandText.example);
    }

    private static Boolean parseBoolean(String value) {
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        return null;
    }

    private static Path permissionsFile() {
        return new File(Dominion.instance.getDataFolder(), PermissionConfigLoader.FILE_NAME).toPath();
    }

    private static String operator(CommandSender sender) {
        if (sender instanceof Player player) {
            return player.getName() + "/" + player.getUniqueId();
        }
        return "CONSOLE";
    }
}
