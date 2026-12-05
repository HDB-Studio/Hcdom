package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.DominionAPI;
import org.bukkit.ExplosionResult;
import org.bukkit.block.Block;
import org.bukkit.block.data.Powerable;
import org.bukkit.entity.AbstractWindCharge;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;

/** Controls only the redstone-capable blocks listed by a wind-charge explosion. */
final class WindChargeRedstoneGuard implements Listener {

    private final DominionAPI api;

    WindChargeRedstoneGuard(DominionAPI api) {
        this.api = api;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWindChargeTrigger(EntityExplodeEvent event) {
        if (!(event.getEntity() instanceof AbstractWindCharge)
                || event.getExplosionResult() != ExplosionResult.TRIGGER_BLOCK) {
            return;
        }

        event.blockList().removeIf(block ->
                isRedstoneInteraction(block)
                        && !api.checkEnvironmentFlag(
                        block.getLocation(),
                        AddonFlags.WIND_CHARGE_AFFECT_REDSTONE
                )
        );
    }

    /**
     * The TRIGGER_BLOCK list may also contain non-redstone wind reactions such
     * as candles or breakable decorations. Powerable selects doors, trapdoors,
     * gates, buttons, levers and bells without taking ownership of those other
     * vanilla effects.
     */
    static boolean isRedstoneInteraction(Block block) {
        return block.getBlockData() instanceof Powerable;
    }
}
