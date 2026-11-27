package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.misc.Others;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowman;
import org.bukkit.entity.Wither;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Protects blocks from being broken, placed, replaced by liquids, burned, spread to,
 * melted, formed, decayed or moved by pistons inside a dominion.
 */
public class BlockProtectionListener implements Listener {

    public BlockProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getBlock().getLocation(), Flags.BREAK_BLOCK, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getBlockPlaced().getLocation(), Flags.PLACE, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Block target = event.getBlockClicked().getRelative(event.getBlockFace());
        ProtectionSupport.denyPlayer(event.getPlayer(), target.getLocation(), Flags.PLACE_LIQUID, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        Block target = event.getBlockClicked().getRelative(event.getBlockFace());
        ProtectionSupport.denyPlayer(event.getPlayer(), target.getLocation(), Flags.BREAK_LIQUID, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        Player player = event.getPlayer();
        if (player == null) return;
        // Natural spread and lightning are covered by FIRE_SPREAD; only player-caused fire
        // is judged with the player privilege flag.
        switch (event.getCause()) {
            case FLINT_AND_STEEL, FIREBALL, ARROW ->
                    ProtectionSupport.denyPlayer(player, event.getBlock().getLocation(), Flags.IGNITE, event);
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.BURN_BLOCK, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFireSpread(BlockSpreadEvent event) {
        if (event.getSource().getType() != Material.FIRE) return;
        ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.FIRE_SPREAD, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFade(BlockFadeEvent event) {
        Material type = event.getBlock().getType();
        if (type == Material.ICE || type == Material.FROSTED_ICE || type == Material.PACKED_ICE
                || type == Material.BLUE_ICE) {
            ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.ICE_MELT, event);
        } else if (type == Material.SNOW || type == Material.SNOW_BLOCK) {
            ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.SNOW_MELT, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        Material type = event.getNewState().getType();
        if (type == Material.ICE || type == Material.FROSTED_ICE) {
            ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.ICE_FORM, event);
        } else if (type == Material.SNOW) {
            ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.SNOW_ACCUMULATION, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLeavesDecay(LeavesDecayEvent event) {
        ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.DECAY, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLiquidFlow(BlockFromToEvent event) {
        Material type = event.getBlock().getType();
        if (type == Material.WATER || type == Material.BUBBLE_COLUMN) {
            ProtectionSupport.denyEnvironment(event.getToBlock().getLocation(), Flags.FLOW_IN_WATER, event);
        } else if (type == Material.LAVA) {
            ProtectionSupport.denyEnvironment(event.getToBlock().getLocation(), Flags.FLOW_IN_LAVA, event);
        }
    }

    /**
     * Splits hopper protection into two directions:
     * <ul>
     *     <li>{@link Flags#HOPPER_IN}: an outside hopper pushes items into a dominion.</li>
     *     <li>{@link Flags#HOPPER_OUTSIDE}: a hopper takes items out of a dominion.</li>
     * </ul>
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHopperMove(InventoryMoveItemEvent event) {
        Inventory initiator = event.getInitiator();
        if (initiator != null && !isHopper(initiator.getHolder())) {
            return;
        }
        Location source = locationOf(event.getSource());
        Location destination = locationOf(event.getDestination());
        if (source == null || destination == null
                || source.getWorld() == null || destination.getWorld() == null
                || !source.getWorld().equals(destination.getWorld())) {
            return;
        }

        DominionDTO sourceDominion = CacheManager.instance.getDominion(source);
        DominionDTO destinationDominion = CacheManager.instance.getDominion(destination);
        Integer sourceId = sourceDominion == null ? null : sourceDominion.getId();
        Integer destinationId = destinationDominion == null ? null : destinationDominion.getId();

        if (checksOutgoing(sourceId, destinationId)
                && !Others.checkEnvironmentFlag(source, Flags.HOPPER_OUTSIDE, event)) {
            return;
        }
        if (checksIncoming(sourceId, destinationId)) {
            Others.checkEnvironmentFlag(destination, Flags.HOPPER_IN, event);
        }
    }

    static boolean checksOutgoing(@Nullable Integer sourceId, @Nullable Integer destinationId) {
        return sourceId != null && !sourceId.equals(destinationId);
    }

    static boolean checksIncoming(@Nullable Integer sourceId, @Nullable Integer destinationId) {
        return destinationId != null && !destinationId.equals(sourceId);
    }

    private static boolean isHopper(InventoryHolder holder) {
        if (holder instanceof BlockInventoryHolder blockHolder) {
            return blockHolder.getBlock().getType() == Material.HOPPER;
        }
        if (holder instanceof HopperMinecart) {
            return true;
        }
        return false;
    }

    private static @Nullable Location locationOf(@Nullable Inventory inventory) {
        if (inventory == null) return null;
        InventoryHolder holder = inventory.getHolder();
        if (holder instanceof BlockInventoryHolder blockHolder) {
            return blockHolder.getBlock().getLocation();
        }
        if (holder instanceof DoubleChest doubleChest) {
            return doubleChest.getLocation();
        }
        if (holder instanceof Entity entity) {
            return entity.getLocation();
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block block : event.getBlocks()) {
            if (ProtectionSupport.denyEnvironment(block.getRelative(event.getDirection()).getLocation(),
                    Flags.PISTON_OUTSIDE, event)) {
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block block : event.getBlocks()) {
            if (ProtectionSupport.denyEnvironment(block.getRelative(event.getDirection()).getLocation(),
                    Flags.PISTON_OUTSIDE, event)) {
                return;
            }
        }
    }

    /**
     * Covers blocks changed by entities: endermen, falling blocks, snow golems, the wither and
     * the ender dragon.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof Enderman) {
            EnvFlag flag = event.getTo().isAir() ? Flags.ENDER_MAN_PICKUP_BLOCK : Flags.ENDER_MAN_PLACE_BLOCK;
            ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), flag, event);
        } else if (entity instanceof FallingBlock) {
            ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.GRAVITY_BLOCK, event);
        } else if (entity instanceof Snowman) {
            // A snow golem covering the ground with snow is a separate switch from snowfall.
            if (event.getTo() == Material.SNOW) {
                ProtectionSupport.denyEnvironment(event.getBlock().getLocation(),
                        Flags.SNOW_GOLEM_LEAVE_TRAIL, event);
            }
        } else if (entity instanceof Wither) {
            ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.WITHER_BREAK_BLOCK, event);
        } else if (entity instanceof EnderDragon) {
            ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.DRAGON_BREAK_BLOCK, event);
        }
    }
}
