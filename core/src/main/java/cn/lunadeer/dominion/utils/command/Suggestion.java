package cn.lunadeer.dominion.utils.command;

import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * Supplies tab completion candidates for one argument.
 * <p>
 * The last element of {@code preArguments} is the token currently being completed (it may be
 * empty when the player opened a fresh argument), so implementations can filter by prefix.
 */
public interface Suggestion {
    List<String> get(CommandSender sender, String... preArguments);
}
