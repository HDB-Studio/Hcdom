package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.TemplateDTO;
import cn.lunadeer.dominion.providers.DominionProvider;
import cn.lunadeer.dominion.providers.TemplateProvider;
import com.destroystokyo.paper.profile.PlayerProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.profile.PlayerTextures;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

final class DominionUiCustomizer implements Listener {

    private static final String DOMINION_HOLDER = "cn.lunadeer.dominion.utils.chestui.MenuHolder";
    private static final Set<String> CUSTOM_PAGED_LIST_ROUTES = Set.of(
            "DOMINION_LIST", "ALL_DOMINIONS", "COPY_SOURCE",
            "PLAYER_DOMINIONS", "MEMBER_LIST", "FLAG_LIST"
    );
    private static final int PREVIOUS_SLOT = 45;
    private static final int INFORMATION_SLOT = 47;
    private static final int HOME_SLOT = 49;
    private static final int SEARCH_SLOT = 51;
    private static final int NEXT_SLOT = 53;
    private static final int SET_TELEPORT_SLOT = 10;
    private static final int RESIZE_SLOT = 12;
    // 纹理仅取自用户指定的 Dominion 4.8.4 moonhades 源码包。
    private static final String PREVIOUS_HEAD_TEXTURE =
            "http://textures.minecraft.net/texture/1dbeb0fbc5e6601fe504702caffdaac0e8ea19e11bcadfbee0d18c89f46bc1fd";
    private static final String NEXT_HEAD_TEXTURE =
            "http://textures.minecraft.net/texture/eb9cecc21d670c1ff2778176225e2850e2ee2f7cf5413bb15667d98dbb3cf8b5";

    private final DominionMoonHadesAddon plugin;
    private final NamespacedKey actionKey;

    DominionUiCustomizer(DominionMoonHadesAddon plugin) {
        this.plugin = plugin;
        this.actionKey = new NamespacedKey(plugin, "ui-action");
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        Inventory inventory = event.getInventory();
        if (!isDominionInventory(inventory)) {
            return;
        }

        String route = currentRoute(player);
        if (route == null) {
            return;
        }
        if (route.equals("MAIN") && !player.isOp() && inventory.getSize() != 27) {
            event.setCancelled(true);
            Component title = event.getView().title();
            runPlayer(player, () -> openCompactPlayerMain(player, inventory, title));
            return;
        }

        rewriteInventory(route, inventory);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        if (!isDominionInventory(top)
                || event.getRawSlot() < 0
                || event.getRawSlot() >= top.getSize()) {
            return;
        }

        ItemStack item = event.getCurrentItem();
        if (item == null || !item.hasItemMeta()) {
            return;
        }
        String action = item.getItemMeta().getPersistentDataContainer()
                .get(actionKey, PersistentDataType.STRING);
        if (action == null) {
            return;
        }

        event.setCancelled(true);
        switch (action) {
            case "home" -> runPlayer(player, () -> openDominionMain(player));
            case "template-search" -> openTemplateSearch(player);
            case "set-teleport" -> setTeleportLocation(player);
            case "open-resize" -> openResize(player);
            case "disabled-page", "reserved-main" -> {
                // Intentionally visible but inactive.
            }
            default -> plugin.getLogger().warning("未知的 Dominion 菜单动作：" + action);
        }
    }

    private void rewriteInventory(String route, Inventory inventory) {
        if (route.equals("MAIN")) {
            int slot = inventory.getSize() == 27 ? 22 : 31;
            inventory.setItem(slot, actionItem(
                    Material.HEART_OF_THE_SEA, "回主菜单", NamedTextColor.AQUA, "reserved-main"
            ));
            return;
        }
        if (route.equals("DASHBOARD")) {
            rewriteDashboard(inventory);
            return;
        }
        if (CUSTOM_PAGED_LIST_ROUTES.contains(route)) {
            rewritePagedList(inventory, false);
            return;
        }
        if (route.equals("TEMPLATE_LIST")) {
            rewritePagedList(inventory, true);
        }
    }

    private void rewritePagedList(Inventory inventory, boolean templateList) {
        if (inventory.getSize() != 54) {
            return;
        }
        rewritePageButton(inventory, PREVIOUS_SLOT, "上一页", PREVIOUS_HEAD_TEXTURE);
        rewritePageButton(inventory, NEXT_SLOT, "下一页", NEXT_HEAD_TEXTURE);
        inventory.setItem(HOME_SLOT, actionItem(
                Material.NETHER_STAR, "领地主菜单", NamedTextColor.YELLOW, "home"
        ));
        if (templateList) {
            inventory.setItem(SEARCH_SLOT, actionItem(
                    Material.SPYGLASS, "搜索权限模板", NamedTextColor.AQUA, "template-search"
            ));
        }

        ItemStack information = inventory.getItem(INFORMATION_SLOT);
        if (information == null || information.getType().isAir()) {
            inventory.setItem(INFORMATION_SLOT, plainItem(
                    Material.WRITABLE_BOOK, "信息", NamedTextColor.WHITE
            ));
        }
    }

    private void rewriteDashboard(Inventory inventory) {
        if (inventory.getSize() != 36) {
            return;
        }
        inventory.setItem(SET_TELEPORT_SLOT, describedActionItem(
                Material.COMPASS,
                "传送点",
                NamedTextColor.AQUA,
                "使用你当前所在的位置。",
                "set-teleport"
        ));
        inventory.setItem(RESIZE_SLOT, describedActionItem(
                Material.PISTON,
                "拓展",
                NamedTextColor.YELLOW,
                "按区块扩展或收缩各方向的边界。",
                "open-resize"
        ));
    }

    private void rewritePageButton(Inventory inventory, int slot, String name, String texture) {
        ItemStack current = inventory.getItem(slot);
        boolean enabled = current != null && !current.getType().isAir();
        ItemStack head = pageHead(name, texture);
        if (!enabled) {
            ItemMeta meta = head.getItemMeta();
            meta.getPersistentDataContainer().set(
                    actionKey, PersistentDataType.STRING, "disabled-page"
            );
            head.setItemMeta(meta);
        }
        inventory.setItem(slot, head);
    }

    private void openCompactPlayerMain(Player player, Inventory source, Component title) {
        try {
            Object manager = chestManager();
            Object session = manager.getClass().getMethod("session", Player.class).invoke(manager, player);
            if (session == null) {
                return;
            }

            Field viewsField = manager.getClass().getDeclaredField("views");
            viewsField.setAccessible(true);
            Object viewsObject = viewsField.get(manager);
            if (!(viewsObject instanceof Map<?, ?> rawViews)) {
                return;
            }
            Object sourceView = rawViews.get(player.getUniqueId());
            if (sourceView == null) {
                return;
            }
            Object handlersObject = sourceView.getClass().getMethod("handlers").invoke(sourceView);
            if (!(handlersObject instanceof Map<?, ?> sourceHandlers)) {
                return;
            }

            long revision = ((Number) session.getClass().getMethod("revision").invoke(session)).longValue();
            Class<?> holderClass = Class.forName(DOMINION_HOLDER);
            var holderConstructor = holderClass.getDeclaredConstructor(UUID.class, long.class);
            holderConstructor.setAccessible(true);
            InventoryHolder holder = (InventoryHolder) holderConstructor
                    .newInstance(player.getUniqueId(), revision);
            Inventory compact = Bukkit.createInventory(holder, 27, title);
            Method setInventory = holderClass.getDeclaredMethod("inventory", Inventory.class);
            setInventory.setAccessible(true);
            setInventory.invoke(holder, compact);

            for (int slot = 0; slot < compact.getSize(); slot++) {
                compact.setItem(slot, glassPlaceholder());
            }
            Map<Integer, Integer> slotMap = Map.of(
                    4, 4,
                    10, 10,
                    12, 12,
                    14, 14,
                    16, 16
            );
            Map<Integer, Object> compactHandlers = new HashMap<>();
            for (Map.Entry<Integer, Integer> entry : slotMap.entrySet()) {
                ItemStack item = source.getItem(entry.getKey());
                if (item != null) {
                    compact.setItem(entry.getValue(), item.clone());
                }
                Object handler = sourceHandlers.get(entry.getKey());
                if (handler != null) {
                    compactHandlers.put(entry.getValue(), handler);
                }
            }
            compact.setItem(22, actionItem(
                    Material.HEART_OF_THE_SEA, "回主菜单", NamedTextColor.AQUA, "reserved-main"
            ));

            Object replacementView = sourceView.getClass().getConstructor(Inventory.class, Map.class)
                    .newInstance(compact, Map.copyOf(compactHandlers));
            @SuppressWarnings("unchecked")
            Map<UUID, Object> views = (Map<UUID, Object>) viewsObject;
            views.put(player.getUniqueId(), replacementView);

            Method transitioning = session.getClass().getMethod("transitioning", boolean.class);
            transitioning.invoke(session, true);
            try {
                player.openInventory(compact);
            } finally {
                transitioning.invoke(session, false);
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("无法打开三行 Dominion 主菜单：" + exception.getMessage());
            player.closeInventory();
        }
    }

    private void openTemplateSearch(Player player) {
        try {
            Object manager = chestManager();
            Method requestInput = manager.getClass().getMethod(
                    "requestInput", Player.class, String.class, Consumer.class
            );
            requestInput.invoke(manager, player, "请输入权限模板名称。",
                    (Consumer<String>) value -> applyTemplateSearch(player, manager, value));
        } catch (Exception exception) {
            plugin.getLogger().warning("无法打开权限模板搜索：" + exception.getMessage());
        }
    }

    private void setTeleportLocation(Player player) {
        DominionDTO dominion = currentDominion(player);
        if (dominion == null) {
            player.sendMessage(Component.text("[领地] 当前领地已不存在。", NamedTextColor.RED));
            return;
        }
        try {
            CompletableFuture<DominionDTO> future = DominionProvider.getInstance()
                    .setDominionTpLocation(player, dominion, player.getLocation());
            Object manager = chestManager();
            Method submit = manager.getClass().getMethod(
                    "submit", Player.class, CompletableFuture.class, Consumer.class
            );
            submit.invoke(manager, player, future, (Consumer<DominionDTO>) ignored -> {
            });
        } catch (Exception exception) {
            plugin.getLogger().warning("无法设置领地传送点：" + exception.getMessage());
        }
    }

    private void openResize(Player player) {
        DominionDTO dominion = currentDominion(player);
        if (dominion == null) {
            player.sendMessage(Component.text("[领地] 当前领地已不存在。", NamedTextColor.RED));
            return;
        }
        try {
            Object manager = chestManager();
            Object navigator = manager.getClass().getMethod("navigator").invoke(manager);
            Class<?> routeClass = Class.forName("cn.lunadeer.dominion.utils.chestui.MenuRoute");
            Object route = routeClass.getMethod("of", String.class).invoke(null, "RESIZE");
            route = routeClass.getMethod("with", String.class, Object.class)
                    .invoke(route, "dom", dominion.getId());
            navigator.getClass().getMethod("push", Player.class, routeClass)
                    .invoke(navigator, player, route);
        } catch (Exception exception) {
            plugin.getLogger().warning("无法打开领地边界调整界面：" + exception.getMessage());
        }
    }

    private void applyTemplateSearch(Player player, Object manager, String input) {
        String query = input.trim().toLowerCase(Locale.ROOT);
        TemplateDTO match = TemplateProvider.getInstance().getTemplates(player.getUniqueId()).stream()
                .filter(template -> template.getName().toLowerCase(Locale.ROOT).contains(query))
                .findFirst()
                .orElse(null);
        try {
            Object navigator = manager.getClass().getMethod("navigator").invoke(manager);
            if (match == null) {
                player.sendMessage(Component.text("[领地] 未找到匹配的权限模板。", NamedTextColor.RED));
                navigator.getClass().getMethod("refresh", Player.class).invoke(navigator, player);
                return;
            }

            Class<?> routeClass = Class.forName("cn.lunadeer.dominion.utils.chestui.MenuRoute");
            Object route = routeClass.getMethod("of", String.class).invoke(null, "TEMPLATE_DETAIL");
            route = routeClass.getMethod("with", String.class, Object.class)
                    .invoke(route, "template", match.getId());
            navigator.getClass().getMethod("push", Player.class, routeClass)
                    .invoke(navigator, player, route);
        } catch (Exception exception) {
            plugin.getLogger().warning("无法应用权限模板搜索：" + exception.getMessage());
        }
    }

    private void openDominionMain(Player player) {
        try {
            Class<?> uiClass = Class.forName("cn.lunadeer.dominion.uis.DominionUi");
            uiClass.getMethod("openChest", Player.class).invoke(null, player);
        } catch (Exception exception) {
            plugin.getLogger().warning("无法打开 Dominion 主菜单：" + exception.getMessage());
            player.closeInventory();
        }
    }

    private String currentRoute(Player player) {
        try {
            Object route = currentRouteObject(player);
            if (route == null) return null;
            return (String) route.getClass().getMethod("id").invoke(route);
        } catch (Exception exception) {
            plugin.getLogger().warning("无法读取 Dominion 菜单路由：" + exception.getMessage());
            return null;
        }
    }

    private DominionDTO currentDominion(Player player) {
        try {
            Object route = currentRouteObject(player);
            if (route == null) return null;
            int dominionId = ((Number) route.getClass().getMethod("integer", String.class)
                    .invoke(route, "dom")).intValue();
            return DominionAPI.getInstance().getDominion(dominionId);
        } catch (Exception exception) {
            plugin.getLogger().warning("无法读取当前领地：" + exception.getMessage());
            return null;
        }
    }

    private Object currentRouteObject(Player player) throws Exception {
        Object manager = chestManager();
        Object session = manager.getClass().getMethod("session", Player.class).invoke(manager, player);
        if (session == null) {
            return null;
        }
        return session.getClass().getMethod("current").invoke(session);
    }

    private Object chestManager() throws Exception {
        Class<?> uiClass = Class.forName("cn.lunadeer.dominion.uis.chest.DominionChestUi");
        Field managerField = uiClass.getDeclaredField("manager");
        managerField.setAccessible(true);
        Object manager = managerField.get(null);
        if (manager == null) {
            throw new IllegalStateException("Dominion ChestUiManager 尚未初始化");
        }
        return manager;
    }

    private boolean isDominionInventory(Inventory inventory) {
        InventoryHolder holder = inventory.getHolder();
        return holder != null && holder.getClass().getName().equals(DOMINION_HOLDER);
    }

    private ItemStack glassPlaceholder() {
        return plainItem(Material.GRAY_STAINED_GLASS_PANE, "", NamedTextColor.WHITE);
    }

    private ItemStack plainItem(Material material, String name, NamedTextColor color) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack actionItem(Material material, String name, NamedTextColor color, String action) {
        ItemStack item = plainItem(material, name, color);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack describedActionItem(
            Material material,
            String name,
            NamedTextColor color,
            String description,
            String action
    ) {
        ItemStack item = actionItem(material, name, color, action);
        ItemMeta meta = item.getItemMeta();
        meta.lore(java.util.List.of(
                Component.text(description, NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)
        ));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack pageHead(String name, String textureUrl) {
        ItemStack item = plainItem(Material.PLAYER_HEAD, name, NamedTextColor.YELLOW);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        try {
            UUID profileId = UUID.nameUUIDFromBytes(textureUrl.getBytes(StandardCharsets.UTF_8));
            PlayerProfile profile = Bukkit.createProfile(profileId);
            PlayerTextures textures = profile.getTextures();
            textures.setSkin(URI.create(textureUrl).toURL());
            profile.setTextures(textures);
            meta.setPlayerProfile(profile);
        } catch (Exception exception) {
            plugin.getLogger().warning("无法应用旧版翻页头颅纹理：" + exception.getMessage());
        }
        item.setItemMeta(meta);
        return item;
    }

    private void runPlayer(Player player, Runnable task) {
        player.getScheduler().run(plugin, scheduled -> task.run(), null);
    }
}
