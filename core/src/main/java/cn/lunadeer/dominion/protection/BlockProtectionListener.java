package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.misc.Others;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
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
import org.bukkit.event.block.EntityBlockFormEvent;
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

import java.util.List;
import java.util.Objects;
import java.util.Set;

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
        // The filled block is the clicked liquid itself; getRelative(face) would check the
        // neighbouring block and could let a protected liquid be collected.
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getBlock().getLocation(), Flags.BREAK_LIQUID, event);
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
        EnvFlag flag = formFlag(event.getNewState().getType(), event instanceof EntityBlockFormEvent);
        if (flag == null) return;
        ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), flag, event);
    }

    /**
     * Frost walker forms {@code FROSTED_ICE} through an entity, while natural freezing forms
     * plain {@code ICE}; the two now have independent switches.
     */
    static @Nullable EnvFlag formFlag(Material newType, boolean entityFormed) {
        if (newType == Material.FROSTED_ICE) {
            return entityFormed ? Flags.ICE_FORM_FROST_WALKER : Flags.ICE_FORM_NATURAL;
        }
        if (newType == Material.ICE) {
            return Flags.ICE_FORM_NATURAL;
        }
        if (newType == Material.SNOW) {
            return Flags.SNOW_ACCUMULATION;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLeavesDecay(LeavesDecayEvent event) {
        ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.DECAY, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLiquidFlow(BlockFromToEvent event) {
        Material type = event.getBlock().getType();
        EnvFlag flag;
        if (type == Material.WATER || type == Material.BUBBLE_COLUMN) {
            flag = Flags.FLOW_IN_WATER;
        } else if (type == Material.LAVA) {
            flag = Flags.FLOW_IN_LAVA;
        } else {
            return;
        }
        // Only a flow that enters a dominion from outside (or from a different dominion) is
        // an "external" flow; water moving inside its own dominion must stay allowed.
        if (!crossesBoundary(event.getBlock(), event.getToBlock())) {
            return;
        }
        ProtectionSupport.denyEnvironment(event.getToBlock().getLocation(), flag, event);
    }

    /** Returns whether {@code to} belongs to a dominion that {@code from} does not belong to. */
    static boolean crossesBoundary(Block from, Block to) {
        DominionDTO target = CacheManager.instance.getDominion(to.getLocation());
        if (target == null) {
            return false;
        }
        DominionDTO source = CacheManager.instance.getDominion(from.getLocation());
        return source == null || !Objects.equals(source.getId(), target.getId());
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
        // The moved blocks never include the piston head itself; a piston placed right next
        // to the border would otherwise extend its head into the dominion unopposed.
        if (pistonHeadDenied(event.getBlock(), event.getDirection())) {
            event.setCancelled(true);
            return;
        }
        handlePistonMove(event, event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        handlePistonMove(event, event.getBlocks(), event.getDirection());
    }

    /**
     * Returns whether extending the piston would put its head across a border.
     * <p>
     * The destination head block decides for an inward extension; for an outward extension
     * the piston base decides, matching the "moving out" rule used for moved blocks.
     */
    static boolean pistonHeadDenied(Block piston, BlockFace direction) {
        Block head = piston.getRelative(direction);
        if (crossesBoundary(piston, head)) {
            return !ProtectionSupport.isAllowed(head, Flags.PISTON_OUTSIDE);
        }
        if (crossesBoundary(head, piston)) {
            return !ProtectionSupport.isAllowed(piston, Flags.PISTON_OUTSIDE);
        }
        return false;
    }

    private void handlePistonMove(org.bukkit.event.Cancellable event, List<Block> blocks,
                                  BlockFace direction) {
        for (Block block : blocks) {
            Block target = block.getRelative(direction);
            // Moving into a dominion: the destination location decides.
            if (crossesBoundary(block, target)
                    && ProtectionSupport.denyEnvironment(target.getLocation(), Flags.PISTON_OUTSIDE, event)) {
                return;
            }
            // Moving out of a dominion: the source location decides, because the target may be
            // wilderness and would otherwise always be allowed.
            if (crossesBoundary(target, block)
                    && ProtectionSupport.denyEnvironment(block.getLocation(), Flags.PISTON_OUTSIDE, event)) {
                return;
            }
        }
    }

    /** A piston move is protected when either its source or its destination crosses a border. */
    static boolean pistonCrossesBoundary(Block source, Block target) {
        return crossesBoundary(source, target) || crossesBoundary(target, source);
    }

    /** Block materials that count as crops for the mob crop-breaking switch. */
    private static final Set<Material> CROP_FALLBACK = Set.of(
            Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS, Material.NETHER_WART);

    /** Returns whether the block is a crop; matched by material so no server registry is needed. */
    static boolean isCrop(Material type) {
        return CROP_FALLBACK.contains(type) || type.name().endsWith("_CROP");
    }

    /**
     * Covers blocks changed by entities: endermen, falling blocks, snow golems, the wither and
     * the ender dragon.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof Enderman) {
            // Picking up and placing blocks share one switch.
            ProtectionSupport.denyEnvironment(event.getBlock().getLocation(),
                    Flags.ENDER_MAN_PICKUP_BLOCK, event);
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
        } else {
            EnvFlag creatureFlag = creatureBlockChangeFlag(entity.getType().name(), event.getBlock().getType());
            if (creatureFlag != null) {
                ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), creatureFlag, event);
            } else if (event.getBlock().getType() == Material.FARMLAND && event.getTo() == Material.DIRT) {
                // Non-player trampling shares the trample switch with players.
                ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.MOB_TRAMPLE, event);
            }
        }
    }

    /**
     * Maps a creature changing a block to its switch.
     * <p>
     * Ravagers and silverfish keep their own switches; any other non-player creature breaking
     * a crop uses {@code mob_break_crops}.
     */
    static @Nullable EnvFlag creatureBlockChangeFlag(String entityType, Material blockType) {
        if ("PLAYER".equals(entityType)) return null;
        if ("RAVAGER".equals(entityType)) return Flags.RAVAGER_BREAK_BLOCK;
        if ("SILVERFISH".equals(entityType)) return Flags.SILVERFISH_INFEST_BLOCK;
        return isCrop(blockType) ? Flags.MOB_BREAK_CROPS : null;
    }
}
