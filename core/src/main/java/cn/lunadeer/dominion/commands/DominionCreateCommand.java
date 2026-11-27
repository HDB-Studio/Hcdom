package cn.lunadeer.dominion.commands;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.providers.DominionProvider;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.command.Argument;
import cn.lunadeer.dominion.utils.command.SecondaryCommand;
import cn.lunadeer.dominion.utils.configuration.ConfigurationPart;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

import static cn.lunadeer.dominion.Dominion.defaultPermission;
import static cn.lunadeer.dominion.misc.Converts.*;
import static cn.lunadeer.dominion.misc.Others.autoPoints;
import static cn.lunadeer.dominion.misc.Others.toChunkCuboid;

public class DominionCreateCommand {

    public static class DominionCreateCommandText extends ConfigurationPart {
        public String createDescription = "Create a new dominion using selected points.";
        public String autoCreateDescription = "Automatically create a dominion around your current position.";
        public String autoCreateDisabled = "Automatic claiming is disabled.";
    }

    public static SecondaryCommand create = new SecondaryCommand("create", List.of(
            new Argument("name", true)
    ), Language.dominionCreateCommandText.createDescription) {
        @Override
        public void executeHandler(CommandSender sender) {
            try {
                Player player = toPlayer(sender);
                World world = player.getWorld();
                Location[] points = getSelectedPoints(player);
                CuboidDTO cuboidDTO = toChunkCuboid(world, new CuboidDTO(points[0], points[1]));
                DominionProvider.getInstance().createDominion(
                        sender,
                        getArgumentValue(0),
                        player.getUniqueId(),
                        world, cuboidDTO,
                        false
                );
            } catch (Exception e) {
                Notification.error(sender, e);
            }
        }
    }.needPermission(defaultPermission).register();

    public static SecondaryCommand autoCreate = new SecondaryCommand("auto_create", List.of(
            new Argument("name", true)
    ), Language.dominionCreateCommandText.autoCreateDescription) {
        @Override
        public void executeHandler(CommandSender sender) {
            autoCreate(sender, getArgumentValue(0));
        }
    }.needPermission(defaultPermission).register();

    public static void autoCreate(CommandSender sender, String dominionName) {
        try {
            Player player = toPlayer(sender);
            if (Configuration.autoCreateRadius < 0) {
                Notification.error(player, Language.dominionCreateCommandText.autoCreateDisabled);
                return;
            }
            World world = player.getWorld();
            Location[] points = autoPoints(player);
            CuboidDTO cuboidDTO = new CuboidDTO(points[0], points[1]);
            DominionProvider.getInstance().createDominion(
                    sender,
                    dominionName,
                    player.getUniqueId(),
                    world, cuboidDTO,
                    false
            );
        } catch (Exception e) {
            Notification.error(sender, e);
        }
    }

}
