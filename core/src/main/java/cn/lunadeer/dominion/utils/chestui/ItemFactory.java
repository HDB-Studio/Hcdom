package cn.lunadeer.dominion.utils.chestui;

import cn.lunadeer.dominion.utils.chestui.config.ItemAppearance;
import cn.lunadeer.dominion.utils.LegacyToMiniMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ItemFactory {
    private static volatile Function<UUID, PlayerProfile> headProfileProvider;

    /**
     * Glint enchantment resolved by name so the same code works on 1.20.x ({@code DURABILITY})
     * and on newer versions where the field is called {@code UNBREAKING}.
     */
    static final Enchantment GLINT = resolveGlint();

    private ItemFactory() {}

    private static Enchantment resolveGlint() {
        for (String name : new String[]{"UNBREAKING", "DURABILITY"}) {
            try {
                return (Enchantment) Enchantment.class.getField(name).get(null);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        return null;
    }

    static void setHeadProfileProvider(Function<UUID, PlayerProfile> provider) {
        headProfileProvider = provider;
    }

    /**
     * Builds a menu item from an existing item, replacing only its name and lore.
     * <p>
     * Material, amount, enchantments, attribute modifiers, custom model data and every
     * other piece of metadata stay exactly as they were.
     */
    static ItemStack decorate(Player viewer, ItemStack base, String name, List<String> lore,
                              Map<String, ?> placeholders) {
        ItemStack item = base.clone();
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.displayName(LegacyToMiniMessage.parse(TextRenderer.render(viewer, name, placeholders))
                .decoration(TextDecoration.ITALIC, false));
        List<Component> renderedLore = new ArrayList<>();
        for (String line : lore) {
            renderedLore.add(LegacyToMiniMessage.parse(TextRenderer.render(viewer, line, placeholders))
                    .decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(renderedLore);
        item.setItemMeta(meta);
        return item;
    }

    static ItemStack create(Player viewer, ItemAppearance appearance, String name, List<String> lore,
                            Map<String, ?> placeholders, UUID headOwner) {
        ItemStack item = new ItemStack(appearance.material(), appearance.amount());
        ItemMeta meta = item.getItemMeta();
        Component displayName = LegacyToMiniMessage.parse(TextRenderer.render(viewer, name, placeholders))
                .decoration(TextDecoration.ITALIC, false);
        meta.displayName(displayName);
        List<Component> renderedLore = new ArrayList<>();
        for (String line : lore) {
            renderedLore.add(LegacyToMiniMessage.parse(TextRenderer.render(viewer, line, placeholders))
                    .decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(renderedLore);
        if (appearance.customModelData() != null) meta.setCustomModelData(appearance.customModelData());
        ItemModelSupport.apply(meta, appearance.itemModel());
        if (appearance.glow()) {
            if (GLINT != null) meta.addEnchant(GLINT, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        if (!appearance.itemFlags().isEmpty()) {
            meta.addItemFlags(appearance.itemFlags().toArray(ItemFlag[]::new));
        }
        String headTexture = appearance.headTexture();
        if (meta instanceof SkullMeta skull && headTexture != null) {
            applyTexture(skull, headTexture);
        }
        UUID resolvedHead = resolveHead(viewer, appearance.headSource(), headOwner);
        if (meta instanceof SkullMeta skull && resolvedHead != null) {
            Function<UUID, PlayerProfile> provider = headProfileProvider;
            PlayerProfile profile = null;
            try {
                profile = provider == null ? null : provider.apply(resolvedHead);
            } catch (IllegalArgumentException | IllegalStateException | NoSuchMethodError ignored) {
            }
            if (profile != null) {
                try {
                    skull.setOwnerProfile(profile);
                } catch (IllegalArgumentException | NoSuchMethodError ignored) {
                }
            }
        }
        item.setItemMeta(meta);
        return item;
    }

    private static void applyTexture(SkullMeta skull, String base64) {
        try {
            String json = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
            Matcher matcher = Pattern.compile("\"SKIN\"\\s*:\\s*\\{\\s*\"url\"\\s*:\\s*\"([^\"]+)\"")
                    .matcher(json);
            if (!matcher.find()) return;
            PlayerProfile profile = Bukkit.createPlayerProfile(
                    UUID.nameUUIDFromBytes(base64.getBytes(StandardCharsets.UTF_8)), "hcdom");
            profile.getTextures().setSkin(new URL(matcher.group(1)));
            skull.setOwnerProfile(profile);
        } catch (Throwable ignored) {
        }
    }

    private static UUID resolveHead(Player viewer, String source, UUID dynamic) {
        if (source == null || source.equalsIgnoreCase("dynamic")) return dynamic;
        if (source.equalsIgnoreCase("viewer")) return viewer.getUniqueId();
        if (source.equalsIgnoreCase("none")) return null;
        try {
            return UUID.fromString(source);
        } catch (IllegalArgumentException ignored) {
            return dynamic;
        }
    }
}
