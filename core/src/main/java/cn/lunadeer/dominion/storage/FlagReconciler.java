package cn.lunadeer.dominion.storage;

import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.utils.XLogger;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

final class FlagReconciler {

    private final DataSource dataSource;
    private final DatabaseType type;

    FlagReconciler(DataSource dataSource, DatabaseType type) {
        this.dataSource = dataSource;
        this.type = type;
    }

    SyncResult reconcile() {
        try (Connection connection = dataSource.getConnection()) {
            return reconcile(connection);
        } catch (SQLException exception) {
            throw new IllegalStateException("Failed to reconcile flag columns", exception);
        }
    }

    private static final String BACKFILL_TABLE = "flag_backfill_state";

    private SyncResult reconcile(Connection connection) throws SQLException {
        ensureBackfillStateTable(connection);
        int changed = 0;
        changed += reconcileSplitBurnFlag(connection);
        changed += reconcileSplitFlags(connection);
        changed += reconcileFlags(connection, "dominion", Flags.getActiveEnvFlags());
        changed += reconcileFlags(connection, "dominion", Flags.getActivePriFlags());
        changed += reconcileFlags(connection, "dominion_member", Flags.getActivePriFlags());
        changed += reconcileFlags(connection, "dominion_group", Flags.getActivePriFlags());
        changed += reconcileFlags(connection, "privilege_template", Flags.getActivePriFlags());
        return new SyncResult(changed);
    }

    private int reconcileSplitFlags(Connection connection) throws SQLException {
        int changed = 0;
        for (Flag flag : Flags.getActiveFlags()) {
            List<Flag> sources = Flags.getLegacySources(flag);
            if (sources.isEmpty()) continue;
            if (flag instanceof EnvFlag) {
                changed += reconcileSplitFlagColumn(connection, "dominion", sources, flag);
            } else if (flag instanceof PriFlag) {
                changed += reconcileSplitFlagColumn(connection, "dominion", sources, flag);
                changed += reconcileSplitFlagColumn(connection, "dominion_member", sources, flag);
                changed += reconcileSplitFlagColumn(connection, "dominion_group", sources, flag);
                changed += reconcileSplitFlagColumn(connection, "privilege_template", sources, flag);
            }
        }
        return changed;
    }

    private int reconcileSplitFlagColumn(Connection connection, String tableName, List<Flag> sources, Flag target)
            throws SQLException {
        boolean added = false;
        if (!columnExists(connection, tableName, target.getFlagName())) {
            addFlagColumn(connection, tableName, target);
            added = true;
        }
        List<String> sourceColumns = sources.stream()
                .map(Flag::getFlagName)
                .filter(source -> {
                    try {
                        return columnExists(connection, tableName, source);
                    } catch (SQLException exception) {
                        throw new IllegalStateException(exception);
                    }
                })
                .toList();
        if (sourceColumns.isEmpty()) {
            if (added && Flags.preserveAllowedSpawnEggValue(target)) {
                setFlagColumn(connection, tableName, target.getFlagName(), true);
            }
            if (added) {
                markBackfillComplete(connection, tableName, target);
            }
            return added ? 1 : 0;
        }
        if ((target == Flags.BURN_ENTITY_FIRE || target == Flags.BURN_ENTITY_LAVA)
                && sourceColumns.contains(Flags.BURN_ENTITY.getFlagName())) {
            sourceColumns = List.of(Flags.BURN_ENTITY.getFlagName());
        }
        if (hasBackfillMarker(connection, tableName, target)) {
            return added ? 1 : 0;
        }
        // Spawn-egg values are handled by their own migration path; never copy over them.
        if (!added && Flags.preserveAllowedSpawnEggValue(target)) {
            markBackfillComplete(connection, tableName, target);
            return 0;
        }
        int changed;
        if (added) {
            copyFlagColumns(connection, tableName, sourceColumns, target.getFlagName());
            changed = 1;
        } else {
            changed = copyStillAtMigrationDefault(connection, tableName, sourceColumns, target);
        }
        markBackfillComplete(connection, tableName, target);
        if (changed > 0) {
            XLogger.info("Backfilled {0}.{1} from legacy column(s) {2}",
                    tableName, target.getFlagName(), String.join(", ", sourceColumns));
        }
        return changed > 0 ? 1 : 0;
    }

    /**
     * Copies the legacy value only into rows that still hold the column default. Rows an
     * operator already changed are never overwritten.
     */
    private int copyStillAtMigrationDefault(Connection connection, String tableName,
                                            List<String> sourceColumns, Flag target) throws SQLException {
        String expression = String.join(" AND ", sourceColumns);
        String column = target.getFlagName();
        boolean columnDefault = columnDefault(connection, tableName, column,
                target.getMigrationDefaultValue());
        String sql = "UPDATE " + tableName + " SET " + column + " = (" + expression + ")"
                + " WHERE " + column + " IS NULL"
                + " OR (" + column + " = " + booleanLiteral(columnDefault)
                + " AND " + column + " <> (" + expression + "))";
        try (var statement = connection.createStatement()) {
            return statement.executeUpdate(sql);
        }
    }

    /** Reads the declared default of a boolean column, falling back to the flag's default. */
    private boolean columnDefault(Connection connection, String tableName, String columnName,
                                  boolean fallback) throws SQLException {
        String raw = null;
        DatabaseMetaData metaData = connection.getMetaData();
        try (ResultSet rs = metaData.getColumns(
                DatabaseMetadataScope.catalog(connection),
                DatabaseMetadataScope.schema(connection, type),
                tableName,
                "%")) {
            while (rs.next()) {
                if (columnName.equalsIgnoreCase(rs.getString("COLUMN_NAME"))) {
                    raw = rs.getString("COLUMN_DEF");
                    break;
                }
            }
        }
        if (raw == null && type == DatabaseType.SQLITE) {
            try (var statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("PRAGMA table_info(" + tableName + ")")) {
                while (rs.next()) {
                    if (columnName.equalsIgnoreCase(rs.getString("name"))) {
                        raw = rs.getString("dflt_value");
                        break;
                    }
                }
            }
        }
        if (raw == null) {
            return fallback;
        }
        String normalized = raw.trim().replace("'", "").toLowerCase(Locale.ROOT);
        if ("1".equals(normalized) || "true".equals(normalized) || "t".equals(normalized)) {
            return true;
        }
        if ("0".equals(normalized) || "false".equals(normalized) || "f".equals(normalized)) {
            return false;
        }
        return fallback;
    }

    private void ensureBackfillStateTable(Connection connection) throws SQLException {
        String textType = type.isMySqlFamily() ? "VARCHAR(255)" : "TEXT";
        try (var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS " + BACKFILL_TABLE + " ("
                    + "table_name " + textType + " NOT NULL, "
                    + "flag_name " + textType + " NOT NULL, "
                    + "completed_at BIGINT NOT NULL, "
                    + "PRIMARY KEY (table_name, flag_name))");
        }
    }

    private boolean hasBackfillMarker(Connection connection, String tableName, Flag flag) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM " + BACKFILL_TABLE + " WHERE table_name = ? AND flag_name = ?")) {
            statement.setString(1, tableName);
            statement.setString(2, flag.getFlagName());
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void markBackfillComplete(Connection connection, String tableName, Flag flag) throws SQLException {
        if (hasBackfillMarker(connection, tableName, flag)) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO " + BACKFILL_TABLE + " (table_name, flag_name, completed_at) VALUES (?, ?, ?)")) {
            statement.setString(1, tableName);
            statement.setString(2, flag.getFlagName());
            statement.setLong(3, System.currentTimeMillis());
            statement.executeUpdate();
        }
    }

    private int reconcileSplitBurnFlag(Connection connection) throws SQLException {
        boolean oldBurnExists = columnExists(connection, "dominion", "burn");
        if (!oldBurnExists || columnExists(connection, "dominion", Flags.BURN_ENTITY.getFlagName())) {
            return 0;
        }
        // Keep the intermediate column available as a migration source for
        // installations that still have only the historical `burn` column.
        addFlagColumn(connection, "dominion", Flags.BURN_ENTITY);
        copyFlagColumn(connection, "dominion", "burn", Flags.BURN_ENTITY.getFlagName());
        return 1;
    }

    private int reconcileFlags(Connection connection, String tableName, List<? extends Flag> flags) throws SQLException {
        int changed = 0;
        for (Flag flag : flags) {
            if (!columnExists(connection, tableName, flag.getFlagName())) {
                addFlagColumn(connection, tableName, flag);
                changed++;
            }
            changed += backfillNullValues(connection, tableName, flag);
        }
        return changed;
    }

    private void addFlagColumn(Connection connection, String tableName, Flag flag) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + tableName + " ADD COLUMN " + flag.getFlagName() + " "
                    + boolType() + " NOT NULL DEFAULT " + booleanLiteral(flag.getMigrationDefaultValue()));
        }
    }

    private int backfillNullValues(Connection connection, String tableName, Flag flag) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE " + tableName + " SET " + flag.getFlagName() + " = ? WHERE " + flag.getFlagName() + " IS NULL")) {
            statement.setBoolean(1, flag.getDefaultValue());
            return statement.executeUpdate();
        }
    }

    private void copyFlagColumn(Connection connection, String tableName, String sourceColumn, String targetColumn) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE " + tableName + " SET " + targetColumn + " = " + sourceColumn);
        }
    }

    private void copyFlagColumns(Connection connection, String tableName, List<String> sourceColumns, String targetColumn)
            throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE " + tableName + " SET " + targetColumn + " = "
                    + String.join(" AND ", sourceColumns));
        }
    }

    private void setFlagColumn(Connection connection, String tableName, String targetColumn, boolean value)
            throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE " + tableName + " SET " + targetColumn + " = "
                    + booleanLiteral(value));
        }
    }

    private boolean columnExists(Connection connection, String tableName, String columnName) throws SQLException {
        DatabaseMetaData metaData = connection.getMetaData();
        String normalized = columnName.toLowerCase(Locale.ROOT);
        try (ResultSet rs = metaData.getColumns(
                DatabaseMetadataScope.catalog(connection),
                DatabaseMetadataScope.schema(connection, type),
                tableName,
                "%")) {
            while (rs.next()) {
                if (normalized.equals(rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        if (type == DatabaseType.SQLITE) {
            try (var statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("PRAGMA table_info(" + tableName + ")")) {
                while (rs.next()) {
                    if (normalized.equals(rs.getString("name").toLowerCase(Locale.ROOT))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private String boolType() {
        return type.isMySqlFamily() ? "TINYINT(1)" : "BOOLEAN";
    }

    private String booleanLiteral(boolean value) {
        if (type.isMySqlFamily()) {
            return value ? "1" : "0";
        }
        return value ? "true" : "false";
    }

    record SyncResult(int changedEntries) {
    }
}
