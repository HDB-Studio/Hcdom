package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerAttemptPickupItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Protects interactive blocks and entities: containers, doors, redstone components,
 * workstations, beds, signs, hanging entities, armor stands and item frames.
 */
public class InteractProtectionListener implements Listener {

    public InteractProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null) return;
        Player player = event.getPlayer();
        Material type = block.getType();

        if (event.getAction() == Action.PHYSICAL) {
            // Trampling crops and stepping on pressure plates happen without a right click.
            if (type == Material.FARMLAND) {
                // Players and non-player entities share the trample switch.
                ProtectionSupport.denyEnvironment(block.getLocation(), Flags.MOB_TRAMPLE, event);
            } else if (type.name().endsWith("_PRESSURE_PLATE")) {
                ProtectionSupport.denyPlayer(player, block.getLocation(), Flags.PRESSURE, event);
            }
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = event.getItem();
        if (item != null) {
            Material itemType = item.getType();
            if (itemType == Material.BONE_MEAL) {
                if (ProtectionSupport.denyPlayer(player, block.getLocation(), Flags.FERTILIZER, event)) return;
            } else if (isSeed(itemType)
                    && (type == Material.FARMLAND || type == Material.SOUL_SAND || type == Material.SOUL_SOIL)) {
                if (ProtectionSupport.denyPlayer(player, block.getLocation(), Flags.SOWING, event)) return;
            }
        }

        PriFlag flag = flagFor(type);
        if (flag == null) return;
        ProtectionSupport.denyPlayer(player, block.getLocation(), flag, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Entity clicked = event.getRightClicked();
        Player player = event.getPlayer();
        if (clicked instanceof ItemFrame) {
            ProtectionSupport.denyPlayer(player, clicked.getLocation(), Flags.ITEM_FRAME_CONTENT, event);
            return;
        }
        if (clicked instanceof ArmorStand) {
            // Equipment changes are handled by PlayerArmorStandManipulateEvent to avoid
            // reporting the same denial twice.
            return;
        }
        ItemStack hand = player.getInventory().getItem(event.getHand());
        if (hand == null) return;
        Material type = hand.getType();
        PriFlag flag = switch (type) {
            case LEAD -> Flags.LEASH;
            case SHEARS -> Flags.SHEAR;
            case BONE_MEAL -> Flags.FERTILIZER;
            default -> type.name().endsWith("_DYE") ? Flags.DYE : null;
        };
        if (flag == null && clicked instanceof AbstractVillager) {
            flag = Flags.TRADE;
        }
        if (flag == null && (clicked instanceof org.bukkit.entity.Animals
                || clicked instanceof org.bukkit.entity.AbstractHorse)) {
            flag = Flags.FEED;
        }
        if (flag != null) {
            ProtectionSupport.denyPlayer(player, clicked.getLocation(), flag, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArmorStandManipulate(PlayerArmorStandManipulateEvent event) {
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getRightClicked().getLocation(),
                Flags.ARMOR_STAND_INTERACTIVE, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHarvest(PlayerHarvestBlockEvent event) {
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getHarvestedBlock().getLocation(),
                Flags.HARVEST, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickUp(PlayerAttemptPickupItemEvent event) {
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getItem().getLocation(), Flags.PICK_UP, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getPlayer().getLocation(), Flags.DROP_ITEM, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent event) {
        Entity entity = event.getEntity();
        if (entity == null) return;
        ProtectionSupport.denyPlayer(event.getPlayer(), entity.getLocation(), Flags.PLACE_HANGING_ENTITY, event);
    }

    /**
     * Maps a block material to the privilege flag that guards its right-click behaviour.
     *
     * @param type the clicked block material
     * @return the flag, or {@code null} when the block has no guarded interaction
     */
    private static @Nullable PriFlag flagFor(Material type) {
        if (Tag.DOORS.isTagged(type)) return Flags.DOOR;
        if (Tag.TRAPDOORS.isTagged(type)) return Flags.TRAPDOOR;
        if (Tag.FENCE_GATES.isTagged(type)) return Flags.FENCE_GATE;
        if (Tag.BUTTONS.isTagged(type)) return Flags.BUTTON;
        if (Tag.SHULKER_BOXES.isTagged(type)) return Flags.SHULKER_BOX;
        if (Tag.ANVIL.isTagged(type)) return Flags.ANVIL;
        if (Tag.BEDS.isTagged(type)) return Flags.BED;
        if (Tag.FLOWER_POTS.isTagged(type)) return Flags.FLOWER_POT;
        if (Tag.SIGNS.isTagged(type)) return Flags.EDIT_SIGN;
        // Materials introduced after 1.20.1 are matched by name so this module keeps compiling
        // against the lowest supported API.
        return switch (type.name()) {
            case "LEVER" -> Flags.LEVER;
            case "NOTE_BLOCK" -> Flags.NOTE_BLOCK;
            case "REPEATER" -> Flags.REPEATER;
            case "COMPARATOR" -> Flags.COMPARER;
            case "REDSTONE_WIRE" -> Flags.RED_STONE_POWDER;
            case "CHEST", "TRAPPED_CHEST" -> Flags.CHEST;
            case "BARREL" -> Flags.BARREL;
            case "HOPPER" -> Flags.HOPPER;
            case "DROPPER" -> Flags.DROPPER;
            case "DISPENSER" -> Flags.DISPENSER;
            case "FURNACE" -> Flags.FURNACE;
            case "BLAST_FURNACE" -> Flags.BLAST_FURNACE;
            case "SMOKER" -> Flags.SMOKER;
            case "CRAFTING_TABLE" -> Flags.CRAFT;
            case "CRAFTER" -> Flags.CRAFTER;
            case "ENCHANTING_TABLE" -> Flags.ENCHANT;
            case "BREWING_STAND" -> Flags.BREW;
            case "BEACON" -> Flags.BEACON;
            case "JUKEBOX" -> Flags.JUKEBOX;
            case "LECTERN" -> Flags.LECTERN;
            case "CHISELED_BOOKSHELF" -> Flags.BOOKSHELF;
            case "DRAGON_EGG" -> Flags.DRAGON_EGG;
            case "RESPAWN_ANCHOR" -> Flags.ANCHOR;
            case "COPPER_CHEST" -> Flags.COPPER_CHEST;
            case "SHELF" -> Flags.SHELF;
            default -> null;
        };
    }

    private static boolean isSeed(Material type) {
        String name = type.name();
        return name.endsWith("_SEEDS") || name.equals("CARROT") || name.equals("POTATO")
                || name.equals("BEETROOT") || name.equals("PITCHER_POD");
    }
}
