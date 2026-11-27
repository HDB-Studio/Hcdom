package cn.lunadeer.dominion.configuration.permission;

import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;

/**
 * Raised when {@code permissions.yml} violates the permission schema.
 * <p>
 * All problems are collected before the exception is thrown so an operator can
 * fix the whole file in one pass.
 */
public final class PermissionConfigException extends IllegalArgumentException {

    private final List<String> problems;

    public PermissionConfigException(@NotNull List<String> problems) {
        super(format(problems));
        Objects.requireNonNull(problems, "problems");
        this.problems = List.copyOf(problems);
    }

    /**
     * Returns the individual validation problems.
     *
     * @return immutable problem list
     */
    public @NotNull List<String> problems() {
        return problems;
    }

    private static String format(List<String> problems) {
        if (problems == null || problems.isEmpty()) {
            return "Invalid permissions.yml";
        }
        return "Invalid permissions.yml:\n - " + String.join("\n - ", problems);
    }
}
