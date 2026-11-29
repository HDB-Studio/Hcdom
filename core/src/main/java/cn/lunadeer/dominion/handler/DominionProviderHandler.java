package cn.lunadeer.dominion.handler;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.PlayerDTO;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.commands.DominionOperateCommand;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.doos.DominionDOO;
import cn.lunadeer.dominion.economy.EconomyLedger;
import cn.lunadeer.dominion.events.dominion.DominionCreateEvent;
import cn.lunadeer.dominion.events.dominion.DominionDeleteEvent;
import cn.lunadeer.dominion.events.dominion.modify.*;
import cn.lunadeer.dominion.misc.DominionException;
import cn.lunadeer.dominion.providers.DominionProvider;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.configuration.ConfigurationPart;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import static cn.lunadeer.dominion.misc.Asserts.*;
import static cn.lunadeer.dominion.misc.Converts.toPlayer;

/**
 * Handles various dominion-related events such as creation, deletion, size change, renaming, transfer,
 * setting teleportation location, setting messages, setting map color, and setting flags.
 * This class implements the Listener interface to handle events in a Bukkit plugin.
 */
public class DominionProviderHandler extends DominionProvider {

    // A resize writes all six bounds, so overlapping writes must not share an old snapshot.
    private final Set<Integer> resizingDominions = ConcurrentHashMap.newKeySet();

    public static class DominionProviderHandlerText extends ConfigurationPart {
        public String createSuccess = "Create dominion {0} success.";
        public String createFailed = "Create dominion {0} failed, reason: {1}";

        public String resizePositiveSize = "Resize size must be a positive integer.";
        public String resizeInProgress = "Dominion {0} is being resized. Please wait and try again.";
        public String resizeChanged = "Dominion boundaries have changed. Refresh the dominion and try again.";
        public String resizeVerticalUnsupported = "Vertical resizing is not supported. Use north, south, east or west.";
        public String resizeMinChunk = "A dominion must keep at least one chunk in each horizontal direction.";
        public String resizeTooLarge = "Resize size {0} is too large for the world coordinate range.";

        public String expandSuccess = "Expand dominion {0} success.";
        public String expandFailed = "Expand dominion {0} failed, reason: {1}";
        public String contractSuccess = "Contract dominion {0} success.";
        public String contractFailed = "Contract dominion {0} failed, reason: {1}";

        public String deleteSuccess = "Delete dominion {0} success.";
        public String deleteFailed = "Delete dominion {0} failed, reason: {1}";
        public String deleteAlreadyGone = "Dominion {0} no longer exists; nothing was deleted or refunded.";
        public String deleteConfirm = "Use command '{0}' to confirm delete the dominion {1}, this operation cannot be undone.";

        public String renameFailed = "Rename dominion {0} failed, reason: {1}";
        public String renameSuccess = "Rename dominion {0} to {1} success.";
        public String sameName = "The new name is the same as the old name.";

        public String giveSuccess = "Give dominion {0} to {1} success.";
        public String giveFailed = "Give dominion {0} to other failed, reason: {1}";
        public String giveConfirm = "Use command '{0}' to confirm give the dominion {1} to {2}, this operation cannot be undone.";
        public String alreadyBelong = "The dominion {0} already belongs to {1}.";

        public String tpLocationNotInDominion = "The teleportation location is not in the dominion {0}.";
        public String tpLocationSetSuccess = "Set teleportation location for dominion {0} success.";
        public String tpLocationSetFailed = "Set teleportation location for dominion {0} failed, reason: {1}";

        public String setEnterMessageSuccess = "Set enter message for dominion {0} success.";
        public String setEnterMessageFailed = "Set enter message for dominion {0} failed, reason: {1}";
        public String setLeaveMessageSuccess = "Set leave message for dominion {0} success.";
        public String setLeaveMessageFailed = "Set leave message for dominion {0} failed, reason: {1}";

        public String SetMapColorSuccess = "Set map color for dominion {0} success.";
        public String SetMapColorFailed = "Set map color for dominion {0} failed, reason: {1}";

        public String setIconSuccess = "Set icon for dominion {0} success.";
        public String setIconFailed = "Set icon for dominion {0} failed, reason: {1}";
        public String iconNotItem = "This block cannot be used as an icon.";
        public String iconPickHint = "Right click a block to use it as the icon, left click to cancel.";
        public String iconPickCancelled = "Icon selection cancelled.";
        public String iconPickTimeout = "Icon selection timed out.";

        public String setEnvFlagSuccess = "Set env flag {0} to {1} success.";
        public String setEnvFlagFailed = "Set env flag {0} to {1} failed, reason: {2}";
        public String setGuestFlagSuccess = "Set guest flag {0} to {1} success.";
        public String setGuestFlagFailed = "Set guest flag {0} to {1} failed, reason: {2}";

    }

    public DominionProviderHandler(JavaPlugin plugin) {
        instance = this;
    }

    /**
     * One monitor per world: claim, resize and their overlap checks must be serialized inside a
     * world, because two different dominions can otherwise expand into the same free space.
     * <p>
     * This is a single-JVM guard. A multi-server deployment additionally relies on the unique
     * constraints added to the schema, which reject a duplicate claim at the database level.
     */
    private static final ConcurrentHashMap<UUID, Object> WORLD_LOCKS = new ConcurrentHashMap<>();

    private static Object worldLock(UUID worldUid) {
        return WORLD_LOCKS.computeIfAbsent(worldUid, ignored -> new Object());
    }

    @Override
    public CompletableFuture<DominionDTO> createDominion(@NotNull CommandSender operator,
                                                         @NotNull String name, @NotNull UUID owner,
                                                         @NotNull World world, @NotNull CuboidDTO cuboid,
                                                         boolean skipEconomy) {
        DominionCreateEvent event = new DominionCreateEvent(operator, name, owner, world, cuboid);
        event.setSkipEconomy(skipEconomy);
        if (!event.call())
            return EventFutures.completeCancelled(event.getFutureToComplete());
        return event.getFutureToComplete().completeAsync(() -> {
            String operationId = null;
            try {
                DominionDOO toBeCreated = new DominionDOO(
                        event.getOwner(),
                        event.getName(),
                        event.getWorld().getUID(),
                        event.getCuboid()
                );
                DominionDTO inserted;
                // Quota, name and overlap checks read shared state; the insert must follow them
                // without another claim slipping in between, so both happen under one lock.
                synchronized (worldLock(event.getWorld().getUID())) {
                    // name check
                    assertDominionName(event.getName());
                    // amount check
                    assertPlayerDominionAmount(event.getOperator(), event.getWorld().getUID());
                    // size check
                    assertDominionSize(event.getOperator(), event.getWorld().getUID(), event.getCuboid());
                    // intersect check
                    assertDominionIntersect(event.getOperator(), toBeCreated, event.getCuboid());
                    // handle economy
                    if (!event.isSkipEconomy()) {
                        operationId = assertClaimEconomy(event.getOperator(), toBeCreated.getCuboid());
                    }
                    // do db insert
                    try {
                        inserted = DominionDOO.insert(toBeCreated);
                    } catch (Exception insertFailure) {
                        // The money is already gone but the land was never written: pay it back and
                        // record the reversal instead of leaving an unexplained charge.
                        EconomyLedger.reverse(operationId, "dominion insert failed");
                        throw insertFailure;
                    }
                }
                EconomyLedger.attachDominion(operationId, inserted.getId());
                // The gold creation preview is drawn by BoundaryEffectListener after the
                // event future completes, so the operator sees the actual saved bounds.
                Notification.info(event.getOperator(), Language.dominionProviderHandlerText.createSuccess, event.getName());
                return inserted;
            } catch (Exception e) {
                Notification.error(event.getOperator(), Language.dominionProviderHandlerText.createFailed, event.getName(), e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<DominionDTO> setDominionIcon(@NotNull CommandSender operator,
                                                          @NotNull DominionDTO dominion,
                                                          @Nullable ItemStack icon) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                assertDominionAdmin(operator, dominion);
                DominionDTO updated = dominion.setIcon(icon);
                Notification.info(operator, Language.dominionProviderHandlerText.setIconSuccess, dominion.getName());
                return updated;
            } catch (Exception e) {
                Notification.error(operator, Language.dominionProviderHandlerText.setIconFailed, dominion.getName(), e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<DominionDTO> resizeDominion(@NotNull CommandSender operator,
                                                         @NotNull DominionDTO dominion,
                                                         @NotNull DominionReSizeEvent.TYPE type,
                                                         @NotNull DominionReSizeEvent.DIRECTION direction,
                                                         int size) {
        if (direction == DominionReSizeEvent.DIRECTION.UP || direction == DominionReSizeEvent.DIRECTION.DOWN) {
            Notification.error(operator, Language.dominionProviderHandlerText.resizeVerticalUnsupported);
            return CompletableFuture.completedFuture(null);
        }
        if (size <= 0) {
            Notification.error(operator, Language.dominionProviderHandlerText.resizePositiveSize);
            return CompletableFuture.completedFuture(null);
        }
        DominionReSizeEvent event = new DominionReSizeEvent(operator, dominion, type, direction, size);
        if (!event.call()) {
            event.getFutureToComplete().complete(null);
            return event.getFutureToComplete();
        }
        // Listeners may change the amount or target before the operation starts.
        if (event.getSize() <= 0) {
            Notification.error(operator, Language.dominionProviderHandlerText.resizePositiveSize);
            event.getFutureToComplete().complete(null);
            return event.getFutureToComplete();
        }
        Integer dominionId = event.getDominion().getId();
        if (!resizingDominions.add(dominionId)) {
            Notification.error(operator, Language.dominionProviderHandlerText.resizeInProgress, event.getDominion().getName());
            event.getFutureToComplete().complete(null);
            return event.getFutureToComplete();
        }
        try {
            return resizeDominionExclusive(event)
                    .whenComplete((result, failure) -> resizingDominions.remove(dominionId));
        } catch (RuntimeException | Error exception) {
            resizingDominions.remove(dominionId);
            throw exception;
        }
    }

    private CompletableFuture<DominionDTO> resizeDominionExclusive(DominionReSizeEvent event) {
        DominionDTO dominion = event.getDominion();
        CuboidDTO oldCuboid = new CuboidDTO(event.getOldCuboid());
        CuboidDTO newCuboid;
        try {
            newCuboid = event.getNewCuboid();
        } catch (IllegalArgumentException overflow) {
            Notification.error(event.getOperator(), Language.dominionProviderHandlerText.resizeTooLarge, event.getSize());
            event.getFutureToComplete().complete(null);
            return event.getFutureToComplete();
        }
        return event.getFutureToComplete().completeAsync(() -> {
            long amount = newCuboid.minusSquareWith(oldCuboid);
            if (amount == 0) {
                return null;
            }
            boolean expand = amount > 0;
            String operationId = null;
            try {
                if (newCuboid.xLength() < 16 || newCuboid.zLength() < 16) {
                    throw new DominionException(Language.dominionProviderHandlerText.resizeMinChunk);
                }
                // Two different dominions could otherwise expand into the same free space:
                // the overlap check and the write must be serialized per world.
                synchronized (worldLock(dominion.getWorldUid())) {
                    // Menus and the throttled cache can retain a snapshot after an earlier resize.
                    // Never persist that snapshot over newer bounds, even once the previous task is done.
                    DominionDOO current = DominionDOO.select(dominion.getId());
                    if (current == null
                            || !Arrays.equals(current.getCuboid().getPos1(), oldCuboid.getPos1())
                            || !Arrays.equals(current.getCuboid().getPos2(), oldCuboid.getPos2())) {
                        throw new DominionException(Language.dominionProviderHandlerText.resizeChanged);
                    }
                    assertDominionManageFlag(event.getOperator(), current, Flags.RESIZE);
                    assertDominionSize(event.getOperator(), current.getWorldUid(), newCuboid);
                    assertDominionIntersect(event.getOperator(), current, newCuboid);
                    if (!event.isSkipEconomy()) {
                        if (expand) {
                            operationId = assertExpandEconomy(event.getOperator(), oldCuboid, newCuboid);
                        } else {
                            operationId = assertContractEconomy(event.getOperator(), oldCuboid, newCuboid);
                        }
                    }
                    try {
                        event.setDominion(dominion.setCuboid(newCuboid));
                    } catch (Exception resizeFailure) {
                        if (expand) {
                            EconomyLedger.reverse(operationId, "resize write failed");
                        } else {
                            // The land never shrank although the refund already happened; the ledger
                            // row is the evidence and must be reconciled by a human, never re-charged.
                            EconomyLedger.markManual(operationId, "contract write failed after refund");
                        }
                        throw resizeFailure;
                    }
                    // The gold/red resize preview is drawn by BoundaryEffectListener once the
                    // future completes, using the changed strip.
                    if (expand) {
                        Notification.info(event.getOperator(), Language.dominionProviderHandlerText.expandSuccess, current.getName());
                    } else {
                        Notification.info(event.getOperator(), Language.dominionProviderHandlerText.contractSuccess, current.getName());
                    }
                    return event.getDominion();
                }
            } catch (Exception e) {
                if (expand) {
                    Notification.error(event.getOperator(), Language.dominionProviderHandlerText.expandFailed, dominion.getName(), e.getMessage());
                } else {
                    Notification.error(event.getOperator(), Language.dominionProviderHandlerText.contractFailed, dominion.getName(), e.getMessage());
                }
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<DominionDTO> deleteDominion(@NotNull CommandSender operator,
                                                         @NotNull DominionDTO dominion,
                                                         boolean skipEconomy,
                                                         boolean force) {
        DominionDeleteEvent event = new DominionDeleteEvent(operator, dominion);
        event.setForce(force);
        event.setSkipEconomy(skipEconomy);
        if (!event.call())
            return CompletableFuture.completedFuture(null);
        return CompletableFuture.supplyAsync(() -> {
            try {
                assertDominionOwner(event.getOperator(), dominion);
                if (!event.isForce()) {
                    Notification.warn(event.getOperator(), Language.dominionProviderHandlerText.deleteConfirm, DominionOperateCommand.delete.getUsage(), event.getDominion().getName());
                    return null;
                }
                int removed = DominionDOO.deleteById(event.getDominion().getId());
                if (removed <= 0) {
                    // Already deleted by a concurrent request: a delete must settle exactly once,
                    // so a second request must not issue another refund.
                    throw new DominionException(Language.dominionProviderHandlerText.deleteAlreadyGone, event.getDominion().getName());
                }
                Notification.info(event.getOperator(), Language.dominionProviderHandlerText.deleteSuccess, event.getDominion().getName());
                if (!event.isSkipEconomy()) {
                    try {
                        assertDeleteEconomy(event.getOperator(), event.getDominion().getCuboid());
                    } catch (Exception refundFailure) {
                        // The territory row is already gone. A ledger or provider problem must not
                        // be reported as a failed delete; it surfaces in the unsettled report.
                        XLogger.error("Delete refund could not be recorded: {0}", refundFailure.getMessage());
                        XLogger.error(refundFailure);
                    }
                }
                return event.getDominion();
            } catch (Exception e) {
                Notification.error(event.getOperator(), Language.dominionProviderHandlerText.deleteFailed, event.getDominion().getName(), e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<DominionDTO> renameDominion(@NotNull CommandSender operator,
                                                         @NotNull DominionDTO dominion,
                                                         @NotNull String newName) {
        DominionRenameEvent event = new DominionRenameEvent(operator, dominion, newName);
        if (!event.call())
            return EventFutures.completeCancelled(event.getFutureToComplete());
        return event.getFutureToComplete().completeAsync(() -> {
            try {
                assertDominionManageFlag(event.getOperator(), dominion, Flags.RENAME);
                if (Objects.equals(event.getOldName(), event.getNewName())) {
                    throw new DominionException(Language.dominionProviderHandlerText.sameName);
                }
                assertDominionName(event.getNewName());
                event.setDominion(dominion.setName(event.getNewName()));
                Notification.info(event.getOperator(), Language.dominionProviderHandlerText.renameSuccess, event.getOldName(), event.getNewName());
                return event.getDominion();
            } catch (Exception e) {
                Notification.error(event.getOperator(), Language.dominionProviderHandlerText.renameFailed, event.getOldName(), e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<DominionDTO> transferDominion(@NotNull CommandSender operator,
                                                           @NotNull DominionDTO dominion,
                                                           @NotNull PlayerDTO newOwner,
                                                           boolean force) {
        DominionTransferEvent event = new DominionTransferEvent(operator, dominion, newOwner);
        event.setForce(force);
        if (!event.call())
            return EventFutures.completeCancelled(event.getFutureToComplete());
        return event.getFutureToComplete().completeAsync(() -> {
            try {
                assertDominionOwner(event.getOperator(), event.getDominion());
                Player newOwnerBukkit = toPlayer(event.getNewOwner().getUuid());
                if (newOwnerBukkit.getUniqueId().equals(event.getOldOwner().getUuid())) {
                    throw new DominionException(Language.dominionProviderHandlerText.alreadyBelong,
                            event.getDominion().getName(), newOwnerBukkit.getName());
                }
                assertPlayerDominionAmount(newOwnerBukkit, event.getDominion().getWorldUid());
                if (!event.isForce()) {
                    Notification.warn(event.getOperator(), Language.dominionProviderHandlerText.giveConfirm,
                            DominionOperateCommand.give.getUsage(), event.getDominion().getName(), newOwnerBukkit.getName());
                    return null;
                }
                event.setDominion(event.getDominion().setOwner(newOwnerBukkit.getUniqueId()));
                Notification.info(event.getOperator(), Language.dominionProviderHandlerText.giveSuccess,
                        event.getDominion().getName(), newOwnerBukkit.getName());
                return event.getDominion();
            } catch (Exception e) {
                Notification.error(event.getOperator(), Language.dominionProviderHandlerText.giveFailed,
                        event.getDominion().getName(), e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<DominionDTO> setDominionTpLocation(@NotNull CommandSender operator,
                                                                @NotNull DominionDTO dominion,
                                                                @NotNull Location newTpLocation) {
        DominionSetTpLocationEvent event = new DominionSetTpLocationEvent(operator, dominion, newTpLocation);
        if (!event.call())
            return EventFutures.completeCancelled(event.getFutureToComplete());
        return event.getFutureToComplete().completeAsync(() -> {
            try {
                assertDominionOwner(event.getOperator(), event.getDominion());
                DominionDTO d = CacheManager.instance.getCache().getDominionCache().getDominion(event.getNewTpLocation());
                if (d == null || !d.getId().equals(event.getDominion().getId())) {
                    throw new DominionException(Language.dominionProviderHandlerText.tpLocationNotInDominion, event.getDominion().getName());
                }
                event.setDominion(event.getDominion().setTpLocation(event.getNewTpLocation()));
                Notification.info(event.getOperator(), Language.dominionProviderHandlerText.tpLocationSetSuccess, event.getDominion().getName());
                return event.getDominion();
            } catch (Exception e) {
                Notification.error(event.getOperator(), Language.dominionProviderHandlerText.tpLocationSetFailed, event.getDominion().getName(), e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<DominionDTO> setDominionMessage(@NotNull CommandSender operator,
                                                             @NotNull DominionDTO dominion,
                                                             @NotNull DominionSetMessageEvent.TYPE type,
                                                             @NotNull String newMessage) {
        DominionSetMessageEvent event = new DominionSetMessageEvent(operator, dominion, type, newMessage);
        if (!event.call())
            return EventFutures.completeCancelled(event.getFutureToComplete());
        return event.getFutureToComplete().completeAsync(() -> {
            try {
                assertDominionOwner(event.getOperator(), event.getDominion());
                String message = sanitizeCustomMessage(event.getNewMessage());
                if (event.getType() == DominionSetMessageEvent.TYPE.ENTER) {
                    event.setDominion(event.getDominion().setJoinMessage(message));
                    Notification.info(event.getOperator(), Language.dominionProviderHandlerText.setEnterMessageSuccess, event.getDominion().getName());
                } else {
                    event.setDominion(event.getDominion().setLeaveMessage(message));
                    Notification.info(event.getOperator(), Language.dominionProviderHandlerText.setLeaveMessageSuccess, event.getDominion().getName());
                }
                return event.getDominion();
            } catch (Exception e) {
                if (event.getType() == DominionSetMessageEvent.TYPE.ENTER) {
                    Notification.error(event.getOperator(), Language.dominionProviderHandlerText.setEnterMessageFailed, event.getDominion().getName(), e.getMessage());
                } else {
                    Notification.error(event.getOperator(), Language.dominionProviderHandlerText.setLeaveMessageFailed, event.getDominion().getName(), e.getMessage());
                }
                return null;
            }
        });
    }

    /**
     * Keeps player written enter/leave messages from injecting MiniMessage components.
     * Traditional {@code &} colour codes keep working, but angle brackets are replaced so
     * the stored message can never contain click/hover tags.
     */
    private static @NotNull String sanitizeCustomMessage(@NotNull String message) {
        return message.replace('<', '＜').replace('>', '＞');
    }

    @Override
    public CompletableFuture<DominionDTO> setDominionMapColor(@NotNull CommandSender operator,
                                                              @NotNull DominionDTO dominion,
                                                              @NotNull Color newColor) {
        DominionSetMapColorEvent event = new DominionSetMapColorEvent(operator, dominion, newColor);
        if (!event.call())
            return EventFutures.completeCancelled(event.getFutureToComplete());
        return event.getFutureToComplete().completeAsync(() -> {
            try {
                assertDominionOwner(event.getOperator(), event.getDominion());
                event.setDominion(event.getDominion().setColor(event.getNewColor()));
                Notification.info(event.getOperator(), Language.dominionProviderHandlerText.SetMapColorSuccess, event.getDominion().getName());
                return event.getDominion();
            } catch (Exception e) {
                Notification.error(event.getOperator(), Language.dominionProviderHandlerText.SetMapColorFailed, event.getDominion().getName(), e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<DominionDTO> setDominionEnvFlag(@NotNull CommandSender operator,
                                                             @NotNull DominionDTO dominion,
                                                             @NotNull EnvFlag flag,
                                                             boolean newValue) {
        DominionSetEnvFlagEvent event = new DominionSetEnvFlagEvent(operator, dominion, flag, newValue);
        if (!event.call())
            return EventFutures.completeCancelled(event.getFutureToComplete());
        return event.getFutureToComplete().completeAsync(() -> {
            try {
                assertDominionAdmin(event.getOperator(), event.getDominion());
                event.setDominion(event.getDominion().setEnvFlagValue(event.getFlag(), event.getNewValue()));
                Notification.info(event.getOperator(), Language.dominionProviderHandlerText.setEnvFlagSuccess, event.getFlag().getDisplayName(), event.getNewValue());
                return event.getDominion();
            } catch (Exception e) {
                Notification.error(event.getOperator(), Language.dominionProviderHandlerText.setEnvFlagFailed, event.getFlag().getDisplayName(), event.getNewValue(), e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<DominionDTO> setDominionGuestFlag(@NotNull CommandSender operator,
                                                               @NotNull DominionDTO dominion,
                                                               @NotNull PriFlag flag,
                                                               boolean newValue) {
        DominionSetGuestFlagEvent event = new DominionSetGuestFlagEvent(operator, dominion, flag, newValue);
        if (!event.call())
            return EventFutures.completeCancelled(event.getFutureToComplete());
        return event.getFutureToComplete().completeAsync(() -> {
            try {
                assertDominionAdmin(event.getOperator(), event.getDominion());
                event.setDominion(event.getDominion().setGuestFlagValue(event.getFlag(), event.getNewValue()));
                Notification.info(event.getOperator(), Language.dominionProviderHandlerText.setGuestFlagSuccess, event.getFlag().getDisplayName(), event.getNewValue());
                return event.getDominion();
            } catch (Exception e) {
                Notification.error(event.getOperator(), Language.dominionProviderHandlerText.setGuestFlagFailed, event.getFlag().getDisplayName(), event.getNewValue(), e.getMessage());
                return null;
            }
        });
    }

}
