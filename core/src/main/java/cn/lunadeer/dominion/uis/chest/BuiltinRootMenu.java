package cn.lunadeer.dominion.uis.chest;

import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.chestui.ChestUiManager;
import cn.lunadeer.dominion.utils.chestui.MenuNavigator;
import cn.lunadeer.dominion.utils.chestui.MenuRoute;
import cn.lunadeer.dominion.utils.chestui.MenuSession;
import cn.lunadeer.dominion.utils.chestui.MenuView;
import cn.lunadeer.dominion.utils.chestui.MenuViewBuilder;
import cn.lunadeer.dominion.utils.chestui.config.ChestUiConfig;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.entity.Player;

import java.util.Map;

import static cn.lunadeer.dominion.Dominion.adminPermission;

/** Renders the root and confirmation menus. */
final class BuiltinRootMenu extends AbstractBuiltinMenu {
    BuiltinRootMenu(ChestUiManager ui, ChestUiConfig config, MenuNavigator nav) {
        super(ui, config, nav);
    }

    MenuView main(Player player, MenuSession session) {
        MenuViewBuilder view = new MenuViewBuilder(player, session, config, "main", Map.of());
        view.item("info", Map.of(), null, null);
        view.item("server-menu", Map.of(), null, click -> {
            // Hand control back to the server's own menu plugin.
            String command = Configuration.serverMenuCommand;
            ui.close(player);
            // One tick delay so the close packet reaches the client before the other menu opens.
            Scheduler.runTaskLater(() -> Scheduler.runEntityTask(() -> {
                if (!player.performCommand(command)) {
                    Notification.warn(player, config.text("errors.server-menu-unavailable"));
                }
            }, player), 1L);
        });
        view.item("dominions", Map.of(), null, click -> nav.push(player, MenuRoute.of(MenuId.DOMINION_LIST)));
        view.item("create", Map.of(), null, click -> createDominionInput(player));
        view.item("templates", Map.of(), null, click -> nav.push(player, MenuRoute.of(MenuId.TEMPLATE_LIST)));
        if (player.hasPermission(adminPermission)) {
            view.item("all", Map.of(), null, click -> nav.push(player, MenuRoute.of(MenuId.ALL_DOMINIONS)));
            view.item("player-dominions", Map.of(), null, click -> nav.push(player, MenuRoute.of(MenuId.ADMIN_PLAYER_DOMINIONS)));
        } else {
            // Permission-gated buttons keep the filler pane instead of leaving empty slots.
            fillerInstead(view, "all");
            fillerInstead(view, "player-dominions");
        }
        view.item("help", Map.of(), null, click -> {
            Notification.info(player, Configuration.externalLinks.documentation);
            ui.close(player);
        });
        view.item("close", Map.of(), null, click -> ui.close(player));
        return view.build();
    }

    MenuView confirm(Player player, MenuSession session) {
        String summary = session.current().string("summary");
        MenuViewBuilder view = new MenuViewBuilder(player, session, config, "confirm", Map.of("summary", summary));
        view.item("info", Map.of("summary", summary), null, null);
        view.item("confirm", Map.of("summary", summary), null, click -> {
            var action = session.takeConfirmation();
            session.back();
            if (action != null) action.accept(player);
        });
        view.item("cancel", Map.of(), null, click -> {
            session.takeConfirmation();
            nav.back(player);
        });
        return view.build();
    }
}
