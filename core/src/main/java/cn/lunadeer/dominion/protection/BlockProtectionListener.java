package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowman;
import org.bukkit.entity.Wither;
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
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.plugin.java.JavaPlugin;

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
