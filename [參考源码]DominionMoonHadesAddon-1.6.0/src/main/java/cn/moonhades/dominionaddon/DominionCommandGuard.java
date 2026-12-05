package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.events.dominion.modify.DominionReSizeEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.TabCompleteEvent;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class DominionCommandGuard implements Listener {

    private static final Set<String> ROOT_COMMANDS = Set.of("dom", "dominion");
    private static final Set<String> DISABLED_SUBCOMMANDS = Set.of(
            "title_use", "ui", "create_sub", "auto_create_sub", "delete"
    );
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final Component DISABLED_MESSAGE = Component.text(
            "[领地] 此功能已由领地附属禁用。", NamedTextColor.RED
    );
    private static final Component FULL_HEIGHT_MESSAGE = Component.text(
            "[领地] 领地已固定为全 Y，不能调整上下边界。", NamedTextColor.RED
    );
    private static final Component RESIZE_TOO_LARGE_MESSAGE = Component.text(
            "[领地] 输入的区块数过大。", NamedTextColor.RED
    );

    private final DominionMoonHadesAddon plugin;

    DominionCommandGuard(DominionMoonHadesAddon plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        String[] arguments = splitCommand(event.getMessage());
        if (!isDominionCommand(arguments)) {
            return;
        }

        Player player = event.getPlayer();
        if (arguments.length == 1) {
            event.setCancelled(true);
            runPlayer(player, () -> openDominionChest(player));
            return;
        }

        String subcommand = arguments[1].toLowerCase(Locale.ROOT);
        if (DISABLED_SUBCOMMANDS.contains(subcommand)) {
            event.setCancelled(true);
            player.sendMessage(DISABLED_MESSAGE);
            return;
        }
        if (requestsVerticalResize(player, arguments)) {
            event.setCancelled(true);
            player.sendMessage(FULL_HEIGHT_MESSAGE);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDominionResize(DominionReSizeEvent event) {
        if (event.getDirection() != DominionReSizeEvent.DIRECTION.UP
                && event.getDirection() != DominionReSizeEvent.DIRECTION.DOWN) {
            try {
                event.setSize(Math.multiplyExact(event.getSize(), BLOCKS_PER_CHUNK));
            } catch (ArithmeticException exception) {
                event.setCancelled(true);
                event.getOperator().sendMessage(RESIZE_TOO_LARGE_MESSAGE);
            }
            return;
        }
        event.setCancelled(true);
        event.getOperator().sendMessage(FULL_HEIGHT_MESSAGE);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTabComplete(TabCompleteEvent event) {
        String[] arguments = splitBuffer(event.getBuffer());
        if (!isDominionCommand(arguments)) {
            return;
        }

        List<String> completions = new ArrayList<>(event.getCompletions());
        if (arguments.length == 2) {
            completions.removeIf(value -> DISABLED_SUBCOMMANDS.contains(value.toLowerCase(Locale.ROOT)));
        }
        if (isDirectionCompletion(arguments)) {
            completions.removeIf(DominionCommandGuard::isVerticalDirection);
        }
        event.setCompletions(completions);
    }

    private boolean requestsVerticalResize(Player player, String[] arguments) {
        String subcommand = arguments[1].toLowerCase(Locale.ROOT);
        if (subcommand.equals("resize")) {
            if (arguments.length >= 6) {
                return isVerticalDirection(arguments[5]);
            }
            return arguments.length == 5 && isLookingVertically(player);
        }
        if (subcommand.equals("expand") || subcommand.equals("contract")) {
            if (arguments.length >= 4) {
                return isVerticalDirection(arguments[3]);
            }
            return arguments.length == 3 && isLookingVertically(player);
        }
        return false;
    }

    private boolean isDirectionCompletion(String[] arguments) {
        if (arguments.length < 2) {
            return false;
        }
        String subcommand = arguments[1].toLowerCase(Locale.ROOT);
        return (subcommand.equals("resize") && arguments.length == 6)
                || ((subcommand.equals("expand") || subcommand.equals("contract"))
                && arguments.length == 4);
    }

    private boolean isLookingVertically(Player player) {
        float pitch = player.getLocation().getPitch();
        return pitch > 45.0F || pitch < -45.0F;
    }

    private static boolean isVerticalDirection(String value) {
        String normalized = value.toLowerCase(Locale.ROOT);
        return normalized.startsWith("u") || normalized.startsWith("d");
    }

    private boolean isDominionCommand(String[] arguments) {
        if (arguments.length == 0) {
            return false;
        }
        String root = arguments[0].toLowerCase(Locale.ROOT);
        int namespaceSeparator = root.lastIndexOf(':');
        if (namespaceSeparator >= 0) {
            root = root.substring(namespaceSeparator + 1);
        }
        return ROOT_COMMANDS.contains(root);
    }

    private String[] splitCommand(String command) {
        String value = command.startsWith("/") ? command.substring(1) : command;
        value = value.trim();
        return value.isEmpty() ? new String[0] : value.split("\\s+");
    }

    private String[] splitBuffer(String buffer) {
        String value = buffer.startsWith("/") ? buffer.substring(1) : buffer;
        if (value.isEmpty()) {
            return new String[0];
        }
        return value.split("\\s+", -1);
    }

    private void openDominionChest(Player player) {
        try {
            Class<?> uiClass = Class.forName("cn.lunadeer.dominion.uis.DominionUi");
            Method openChest = uiClass.getMethod("openChest", Player.class);
            openChest.invoke(null, player);
        } catch (Exception exception) {
            plugin.getLogger().warning("无法打开 Dominion 箱子主菜单：" + exception.getMessage());
        }
    }

    private void runPlayer(Player player, Runnable task) {
        player.getScheduler().run(plugin, scheduled -> task.run(), null);
    }
}
