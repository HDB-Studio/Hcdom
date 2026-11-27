package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Removes protected blocks from explosion results.
 * <p>
 * Explosions are evaluated per block, so a blast that straddles a dominion border only
 * damages the unprotected side.
 */
public class ExplosionProtectionListener implements Listener {

    public ExplosionProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        EnvFlag flag = explosionFlag(event.getEntity().getType().name());
        if (flag == null) return;
        filterBlocks(event.blockList(), flag);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        filterBlocks(event.blockList(), Flags.BLOCK_EXPLODE);
    }

    private static void filterBlocks(List<Block> blocks, EnvFlag flag) {
        blocks.removeIf(block -> !ProtectionSupport.isAllowed(block, flag));
    }

    /**
     * Maps an exploding entity to its block-damage flag.
     * <p>
     * Types are matched by name so newer entities (for example the sulfur cube) can be handled
     * without compiling against their API classes.
     *
     * @return the flag that guards this explosion, or {@code null} when it destroys no blocks
     */
    static @Nullable EnvFlag explosionFlag(String entityType) {
        return switch (entityType) {
            case "CREEPER", "SULFUR_CUBE" -> Flags.CREEPER_EXPLODE;
            case "TNT", "TNT_MINECART" -> Flags.TNT_EXPLODE;
            // A single switch covers the spawn explosion and every wither skull.
            case "WITHER", "WITHER_SKULL" -> Flags.WITHER_EXPLODE;
            case "ENDER_CRYSTAL" -> Flags.ENDER_CRYSTAL_EXPLODE;
            case "FIREBALL", "SMALL_FIREBALL", "DRAGON_FIREBALL" -> Flags.FIREBALL_EXPLODE;
            // Wind charges do not destroy blocks in vanilla, so there is nothing to filter.
            default -> null;
        };
    }
}
