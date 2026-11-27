package cn.lunadeer.dominion.cache;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.misc.DominionException;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static cn.lunadeer.dominion.misc.Others.isInDominion;

/**
 * The DominionNode class represents a node in the dominion tree structure.
 * <p>
 * DominionNode not store the dominion data, only the id of the dominion.
 */
public class DominionNode {
    private final Integer dominionId;

    public DominionNode(Integer dominionId) {
        this.dominionId = dominionId;
    }

    /**
     * Gets the DominionDTO associated with this node.
     * <p>
     * This method will fetch the DominionDTO from the cache.
     *
     * @return the DominionDTO associated with this node
     */
    public @NotNull DominionDTO getDominion() {
        DominionDTO dominion = CacheManager.instance.getDominion(dominionId);
        if (dominion == null) {
            throw new DominionException(Language.convertsText.unknownDominion, dominionId);
        }
        return dominion;
    }

    /**
     * Gets the dominion ID associated with this node.
     *
     * @return the dominion ID
     */
    public Integer getDominionId() {
        return dominionId;
    }

    /**
     * Builds a dominion node tree from a list of DominionDTOs.
     *
     * @param dominions the list of DominionDTOs to build the tree from
     * @return the list of root DominionNodes
     */
    public static CopyOnWriteArrayList<DominionNode> BuildNodeTree(CopyOnWriteArrayList<DominionDTO> dominions) {
        // Append to a plain list first: growing a CopyOnWriteArrayList one element at a time
        // copies the whole backing array per insert, which is quadratic for large servers.
        List<DominionNode> nodes = new ArrayList<>(dominions.size());
        for (DominionDTO dominion : dominions) {
            nodes.add(new DominionNode(dominion.getId()));
        }
        return new CopyOnWriteArrayList<>(nodes);
    }

    /**
     * Gets the DominionNode that contains the specified location.
     *
     * @param nodes the list of DominionNodes to search
     * @param loc   the location to check
     * @return the DominionNode that contains the location, or null if not found
     */
    public static DominionNode getDominionNodeByLocation(@NotNull CopyOnWriteArrayList<DominionNode> nodes, @NotNull Location loc) {
        return getDominionNodeByLocation(nodes, loc.getWorld().getUID(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }

    /**
     * Gets the DominionNode that contains the specified block coordinate.
     *
     * @param nodes the list of DominionNodes to search
     * @param world the world UUID to check
     * @param x     the block x-coordinate
     * @param y     the block y-coordinate
     * @param z     the block z-coordinate
     * @return the DominionNode that contains the block, or null if not found
     */
    public static DominionNode getDominionNodeByLocation(@NotNull CopyOnWriteArrayList<DominionNode> nodes,
                                                         @NotNull UUID world,
                                                         int x,
                                                         int y,
                                                         int z) {
        for (DominionNode node : nodes) {
            if (isInDominion(node.getDominion(), world, x, y, z)) {
                return node;
            }
        }
        return null;
    }
}
