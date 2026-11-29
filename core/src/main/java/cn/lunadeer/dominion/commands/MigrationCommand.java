package cn.lunadeer.dominion.commands;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.PlayerDTO;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.doos.DominionDOO;
import cn.lunadeer.dominion.doos.PlayerDOO;
import cn.lunadeer.dominion.misc.CommandArguments;
import cn.lunadeer.dominion.misc.DominionException;
import cn.lunadeer.dominion.providers.DominionProvider;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.ResMigration;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.command.Argument;
import cn.lunadeer.dominion.utils.command.SecondaryCommand;
import cn.lunadeer.dominion.utils.configuration.ConfigurationPart;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static cn.lunadeer.dominion.Dominion.adminPermission;
import static cn.lunadeer.dominion.Dominion.defaultPermission;
import static cn.lunadeer.dominion.misc.Converts.toWorld;

public class MigrationCommand {

    public static class MigrationCommandText extends ConfigurationPart {
        public String migrateSuccess = "Migrated residence {0} to dominion successfully.";
        public String migrateFailed = "Failed to migrate residence. Reason: {0}";
        public String missingResidence = "Residence {0} not found.";
        public String notYourResidence = "Residence {0} is not yours.";
        public String migrateDescription = "Migrate a specific residence to dominion.";
        public String migrateAllDescription = "Migrate all residences to dominions.";
        public String notEnabled = "Residence migration is not enabled.";
        public String noData = "No residence data found.";
        public String migratingProgress = "Migrating residences: {0}/{1}";
    }

    /**
     * Secondary command for migration.
     */
    public static SecondaryCommand migrate = new SecondaryCommand("migrate", List.of(
            new Argument("residence_name", true)
    ), Language.migrationCommandText.migrateDescription) {
        @Override
        public void executeHandler(CommandSender sender) {
            migrate(sender, getArgumentValue(0));
        }
    }.needPermission(defaultPermission).register();

    /**
     * Secondary command to migrate all residences.
     * This command will iterate through all residence data and migrate them.
     */
    public static SecondaryCommand migrateAll = new SecondaryCommand("migrate_all", List.of(
    ), Language.migrationCommandText.migrateAllDescription) {
        @Override
        public void executeHandler(CommandSender sender) {
            migrateAll(sender);
        }
    }.needPermission(adminPermission).register();

    /**
     * Handles the migration process.
     *
     * @param sender  the command sender
     * @param resName the name of the residence
     */
    public static void migrate(CommandSender sender, String resName) {
        try {
            if (!Configuration.residenceMigration) {
                Notification.error(sender, Language.migrationCommandText.notEnabled);
                return;
            }
            List<ResMigration.ResidenceNode> res_data = CacheManager.instance.getResidenceCache().getResidenceData();
            if (res_data == null) {
                throw new DominionException(Language.migrationCommandText.noData);
            }
            ResMigration.ResidenceNode resNode = res_data.stream().filter(node -> node.name.equals(resName)).findFirst().orElse(null);
            if (resNode == null) {
                throw new DominionException(Language.migrationCommandText.missingResidence, resName);
            }
            if (sender instanceof Player player && !player.hasPermission(adminPermission) && !player.hasPermission("dominion.admin")) {
                if (!resNode.owner.equals(player.getUniqueId())) {
                    throw new DominionException(Language.migrationCommandText.notYourResidence, resName);
                }
            }
            doMigrateCreate(sender, resNode, ignored -> {
            });
        } catch (Exception e) {
            Notification.error(sender, Language.migrationCommandText.migrateFailed, e.getMessage());
        }
    }

    /**
     * Creates one dominion from a residence.
     * <p>
     * Database work runs asynchronously, while world lookup and the create event stay on the
     * server thread; the callback always runs on the server thread exactly once.
     *
     * @param sender the command sender
     * @param node   the residence node
     * @param done   callback receiving whether the dominion was created
     */
    private static void doMigrateCreate(CommandSender sender, ResMigration.ResidenceNode node,
                                        Consumer<Boolean> done) {
        Scheduler.runTaskAsync(() -> {
            PlayerDTO ownerDTO;
            String name;
            try {
                ownerDTO = PlayerDOO.create(node.owner, node.ownerName);
                name = uniqueName(node.name);
            } catch (Exception e) {
                reportFailure(sender, e);
                Scheduler.runTask(() -> done.accept(false));
                return;
            }
            Scheduler.runTask(() -> {
                World world;
                try {
                    world = toWorld(node.world.getUID());
                } catch (Exception e) {
                    reportFailure(sender, e);
                    done.accept(false);
                    return;
                }
                if (world == null) {
                    reportFailure(sender, new DominionException(Language.migrationCommandText.migrateFailed,
                            "world " + node.world.getUID() + " is not loaded"));
                    done.accept(false);
                    return;
                }
                DominionProvider.getInstance().createDominion(
                                sender, name, ownerDTO.getUuid(), world,
                                new CuboidDTO(node.loc1, node.loc2), true)
                        .whenComplete((dominion, throwable) -> Scheduler.runTaskAsync(() -> {
                            if (throwable != null) {
                                reportFailure(sender, throwable);
                            } else if (dominion != null) {
                                try {
                                    postProcessMigration(sender, node, dominion);
                                } catch (Exception e) {
                                    XLogger.error(e);
                                }
                            }
                            Scheduler.runTask(() -> done.accept(throwable == null && dominion != null));
                        }));
            });
        });
    }

    private static String uniqueName(String base) throws Exception {
        int renameNumber = 0;
        while (DominionDOO.select(renameNumber == 0 ? base : base + "_" + renameNumber) != null) {
            renameNumber++;
        }
        return renameNumber == 0 ? base : base + "_" + renameNumber;
    }

    private static void reportFailure(CommandSender sender, Throwable throwable) {
        String message = throwable == null || throwable.getMessage() == null
                ? "unknown error" : throwable.getMessage();
        Notification.error(sender, Language.migrationCommandText.migrateFailed, message);
        XLogger.error(throwable);
    }

    /**
     * Post-processes the migration after a dominion is created.
     * <p>
     * This method updates the created dominion with additional properties from the residence node,
     * such as teleport location, join/leave messages.
     *
     * @param sender          the command sender
     * @param node            the residence node containing migration data
     * @param dominionCreated the DominionDTO that was created
     * @throws Exception if an error occurs during post processing
     */
    private static void postProcessMigration(CommandSender sender, ResMigration.ResidenceNode node, DominionDTO dominionCreated) throws Exception {
        assert dominionCreated != null : "Migrate Dominion created failed, event.getDominion() is null";
        if (node.tpLoc != null) {
            dominionCreated = dominionCreated.setTpLocation(node.tpLoc);
        }
        if (node.joinMessage != null) {
            dominionCreated = dominionCreated.setJoinMessage(node.joinMessage);
        }
        if (node.leaveMessage != null) {
            dominionCreated = dominionCreated.setLeaveMessage(node.leaveMessage);
        }
    }

    public static void migrateAll(CommandSender sender) {
        if (!Configuration.residenceMigration) {
            Notification.error(sender, Language.migrationCommandText.notEnabled);
            return;
        }
        List<ResMigration.ResidenceNode> res_data = CacheManager.instance.getResidenceCache().getResidenceData();
        if (res_data == null || res_data.isEmpty()) {
            Notification.error(sender, Language.migrationCommandText.noData);
            return;
        }
        migrateNext(sender, res_data, 0, new AtomicInteger());
    }

    /**
     * Migrates residences one at a time so each create event runs on the server thread before the
     * next database write starts.
     */
    private static void migrateNext(CommandSender sender, List<ResMigration.ResidenceNode> nodes,
                                    int index, AtomicInteger successCount) {
        if (index >= nodes.size()) {
            Notification.info(sender, Language.migrationCommandText.migrateSuccess,
                    successCount.get() + "/" + nodes.size());
            return;
        }
        doMigrateCreate(sender, nodes.get(index), success -> {
            if (success) {
                successCount.incrementAndGet();
            }
            if ((index + 1) % 25 == 0) {
                Notification.info(sender, Language.migrationCommandText.migratingProgress,
                        index + 1, nodes.size());
            }
            migrateNext(sender, nodes, index + 1, successCount);
        });
    }
}
