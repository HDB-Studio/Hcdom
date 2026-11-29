package cn.lunadeer.dominion.managers;

import cn.lunadeer.dominion.Dominion;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.storage.DatabaseManager;
import cn.lunadeer.dominion.storage.DatabaseMetadataScope;
import cn.lunadeer.dominion.storage.DatabaseType;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.configuration.ConfigurationPart;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.sql.*;
import java.util.*;

import static cn.lunadeer.dominion.storage.DatabaseSchema.identifier;
import static cn.lunadeer.dominion.storage.DatabaseSchema.primaryKey;
import static cn.lunadeer.dominion.storage.DatabaseSchema.table;

public class DatabaseBackupManager {
    public static class DatabaseManagerText extends ConfigurationPart {
        public String exportingDatabaseTables = "Exporting database tables...";
        public String exportTableFail = "Export table failed, reason: {0}";
        public String exportWorldMappingFail = "Export world uid mapping failed, reason: {0}";
        public String exportDatabaseSuccess = "Export database to {0} successfully.";

        public String fileNotFound = "Database table file path {0} not found.";
        public String importingDatabase = "Importing database...";
        public String fileCorrupted = "Some database table file is missing, please re-export the database tables.";
        public String convertWorldFailed = "The old world {0}({1}) is unable to find in current save, please make sure the world name is exist in current save.";
        public String importDatabaseFail = "Import database failed, reason: {0}";
        public String importDatabaseSuccess = "Import database successfully.";
    }

    /** Resolved on demand so class initialisation never touches the plugin instance. */
    private static File export_path() {
        return new File(Dominion.instance.getDataFolder(), "backup");
    }
    private static final List<String> REQUIRED_IMPORT_TABLES = List.of("player_name", "privilege_template", "dominion", "dominion_group", "dominion_member");
    /**
     * Persisted tables included in a backup. The transient cache-sync tables
     * ({@code cache_update_log}/{@code cache_update_ack}) are excluded because they hold only
     * in-flight updates; restoring them would replay stale changes.
     */
    static final List<String> EXPORT_TABLES = List.of(
            "player_name",
            "privilege_template",
            "dominion",
            "dominion_group",
            "dominion_member",
            "server_info",
            "tp_cache",
            "economy_operation"
    );

    public static void exportTables(CommandSender sender) {
        Scheduler.runTaskAsync(() -> {
            DatabaseManager manager = DatabaseManager.instance;
            if (manager == null || !manager.beginOperation()) {
                Notification.error(sender, Language.databaseManagerText.exportTableFail, "database is shutting down");
                return;
            }
            try {
                Notification.info(sender, Language.databaseManagerText.exportingDatabaseTables);
                if (!export_path().exists()) {
                    boolean re = export_path().mkdirs();
                }
                try {
                    for (String table : EXPORT_TABLES) {
                        exportCsv(table, new File(export_path(), table + ".csv"), primaryKey(table));
                    }
                } catch (Exception e) {
                    Notification.error(sender, Language.databaseManagerText.exportTableFail, e.getMessage());
                    return;
                }
                try {
                    Map<String, String> world_uid_map = Dominion.instance.getServer().getWorlds().stream().collect(HashMap::new, (m, w) -> m.put(w.getName(), w.getUID().toString()), HashMap::putAll);
                    YamlConfiguration world_uid = new YamlConfiguration();
                    for (Map.Entry<String, String> entry : world_uid_map.entrySet()) {
                        world_uid.set(entry.getKey(), entry.getValue());
                    }
                    world_uid.save(new File(export_path(), "world_uid_mapping.yml"));
                } catch (Exception e) {
                    Notification.error(sender, Language.databaseManagerText.exportWorldMappingFail, e.getMessage());
                    return;
                }
                Notification.info(sender, Language.databaseManagerText.exportDatabaseSuccess, export_path().getAbsolutePath());
            } finally {
                manager.endOperation();
            }
        });
    }

    public static void importTables(CommandSender sender) {
        Scheduler.runTaskAsync(() -> {
            DatabaseManager manager = DatabaseManager.instance;
            if (manager == null || !manager.beginOperation()) {
                Notification.error(sender, Language.databaseManagerText.importDatabaseFail, "database is shutting down");
                return;
            }
            try {
                if (!export_path().exists()) {
                    Notification.error(sender, Language.databaseManagerText.fileNotFound, export_path().getAbsolutePath());
                    return;
                }
                Notification.info(sender, Language.databaseManagerText.importingDatabase);
                Map<String, String> world_uid_map = Dominion.instance.getServer().getWorlds().stream().collect(HashMap::new, (m, w) -> m.put(w.getName(), w.getUID().toString()), HashMap::putAll);
                for (String table : REQUIRED_IMPORT_TABLES) {
                    if (!new File(export_path(), table + ".csv").exists()) {
                        Notification.error(sender, Language.databaseManagerText.fileCorrupted);
                        return;
                    }
                }
                try {
                    for (String table : EXPORT_TABLES) {
                        File csv = new File(export_path(), table + ".csv");
                        if (csv.exists()) {
                            importCsv(table, csv);
                        }
                    }

                    File world_uid_mapping = new File(export_path(), "world_uid_mapping.yml");
                    if (world_uid_mapping.exists()) {
                        YamlConfiguration world_uid = YamlConfiguration.loadConfiguration(world_uid_mapping);
                        for (String key : world_uid.getKeys(false)) {
                            if (world_uid_map.containsKey(key)) {
                                String old_uid = world_uid.getString(key);
                                World newWorld = Dominion.instance.getServer().getWorld(key);
                                if (newWorld == null || old_uid == null) {
                                    Notification.warn(sender, Language.databaseManagerText.convertWorldFailed, key, old_uid);
                                    continue;
                                }
                                String new_uid = newWorld.getUID().toString();
                                updateDominionWorldUid(old_uid, new_uid);
                            }
                        }
                    }
                } catch (Exception e) {
                    Notification.error(sender, Language.databaseManagerText.importDatabaseFail, e.getMessage());
                    XLogger.error(e);
                    return;
                }
                Notification.info(sender, Language.databaseManagerText.importDatabaseSuccess);
                CacheManager.instance.reloadCache();
            } finally {
                manager.endOperation();
            }
        });
    }

    private static void exportCsv(String tableName, File file, String orderKey) throws SQLException, IOException {
        StringBuilder builder = new StringBuilder();
        try (Connection connection = DatabaseManager.instance.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT * FROM " + tableName + " ORDER BY " + orderKey)) {
            ResultSetMetaData metaData = rs.getMetaData();
            int columnCount = metaData.getColumnCount();
            for (int i = 1; i <= columnCount; i++) {
                builder.append(metaData.getColumnName(i)).append(",");
            }
            builder.deleteCharAt(builder.length() - 1).append("\n");
            for (int i = 1; i <= columnCount; i++) {
                builder.append(unifiedType(metaData.getColumnType(i))).append(",");
            }
            builder.deleteCharAt(builder.length() - 1).append("\n");
            while (rs.next()) {
                for (int i = 1; i <= columnCount; i++) {
                    Object raw = rs.getObject(i);
                    String value = raw == null ? "" : raw.toString();
                    if (value.contains(",") || value.contains("\"")
                            || value.contains("\n") || value.contains("\r")) {
                        value = "\"" + value.replace("\"", "\"\"") + "\"";
                    }
                    builder.append(value).append(",");
                }
                builder.deleteCharAt(builder.length() - 1).append("\n");
            }
        }
        Files.write(file.toPath(), builder.toString().getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
    }

    private static void importCsv(String tableName, File file) throws IOException, SQLException {
        XLogger.warn("Importing " + tableName + " from " + file.getAbsolutePath());
        String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        List<List<String>> records = parseCsv(content);
        if (records.size() < 2) {
            return;
        }
        List<String> columns = records.get(0);
        List<String> types = records.get(1);
        Set<String> existingColumns = tableColumns(tableName);
        for (int i = 2; i < records.size(); i++) {
            List<String> values = records.get(i);
            if (values.isEmpty() || (values.size() == 1 && values.get(0).isBlank())) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            for (int j = 0; j < columns.size() && j < values.size(); j++) {
                // Keep string values verbatim: trimming them would silently alter user data.
                row.put(columns.get(j).trim(), parseValue(types.get(j).trim(), values.get(j)));
            }
            importRow(tableName, row, existingColumns);
            if ((i - 2) % 100 == 1 || i == records.size() - 1) {
                XLogger.warn("Importing " + tableName + " " + (i - 2) + "/" + (records.size() - 2));
            }
        }
    }

    private static void importRow(String tableName, Map<String, Object> row, Set<String> existingColumns) throws SQLException {
        Map<String, Object> values = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (!existingColumns.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
                continue;
            }
            values.put(identifier(entry.getKey()), entry.getValue());
        }
        if (!values.isEmpty()) {
            insertIgnore(tableName, values);
        }
    }

    private static void updateDominionWorldUid(String oldUid, String newUid) throws SQLException {
        try (Connection connection = DatabaseManager.instance.getConnection();
             PreparedStatement statement = connection.prepareStatement("UPDATE dominion SET world_uid = ? WHERE world_uid = ?")) {
            statement.setString(1, newUid);
            statement.setString(2, oldUid);
            statement.executeUpdate();
        }
    }

    private static void insertIgnore(String tableName, Map<String, Object> values) throws SQLException {
        String sql = insertIgnoreSql(tableName, values.keySet(), primaryKey(tableName), DatabaseManager.instance.getType());
        try (Connection connection = DatabaseManager.instance.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            for (Object value : values.values()) {
                statement.setObject(index++, value);
            }
            statement.executeUpdate();
        }
    }

    static String insertIgnoreSql(String tableName, Collection<String> columns, String conflictColumn, DatabaseType type) {
        StringJoiner columnList = new StringJoiner(", ");
        StringJoiner placeholders = new StringJoiner(", ");
        for (String column : columns) {
            columnList.add(identifier(column));
            placeholders.add("?");
        }
        String prefix = type.isMySqlFamily() ? "INSERT IGNORE INTO" : "INSERT INTO";
        String sql = prefix + " " + table(tableName) + " (" + columnList + ") VALUES (" + placeholders + ")";
        if (type.isMySqlFamily()) {
            return sql;
        }
        return sql + " ON CONFLICT(" + identifier(conflictColumn) + ") DO NOTHING";
    }

    private static Set<String> tableColumns(String tableName) throws SQLException {
        Set<String> columns = new HashSet<>();
        try (Connection connection = DatabaseManager.instance.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            DatabaseType type = DatabaseManager.instance.getType();
            try (ResultSet rs = metaData.getColumns(
                    DatabaseMetadataScope.catalog(connection),
                    DatabaseMetadataScope.schema(connection, type),
                    tableName,
                    "%")) {
                while (rs.next()) {
                    columns.add(rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
                }
            }
            if (columns.isEmpty() && type == DatabaseType.SQLITE) {
                try (Statement statement = connection.createStatement();
                     ResultSet rs = statement.executeQuery("PRAGMA table_info(" + tableName + ")")) {
                    while (rs.next()) {
                        columns.add(rs.getString("name").toLowerCase(Locale.ROOT));
                    }
                }
            }
        }
        return columns;
    }

    /**
     * Parses CSV content into records. Quoted fields may contain commas, quotes and newlines,
     * which the previous "split by newline" implementation could not represent.
     */
    static List<List<String>> parseCsv(String content) {
        List<List<String>> records = new ArrayList<>();
        List<String> record = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                record.add(field.toString());
                field.setLength(0);
            } else if (c == '\n') {
                record.add(field.toString());
                field.setLength(0);
                records.add(record);
                record = new ArrayList<>();
            } else if (c != '\r') {
                field.append(c);
            }
        }
        if (field.length() > 0 || !record.isEmpty()) {
            record.add(field.toString());
            records.add(record);
        }
        return records;
    }

    static List<String> splitCsvLine(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                values.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        values.add(current.toString());
        return values;
    }

    private static Object parseValue(String type, String value) {
        if (value.isEmpty()) return null;
        String trimmed = value.trim();
        return switch (type) {
            case "BOOLEAN" -> Boolean.parseBoolean(trimmed) || "1".equals(trimmed);
            case "INTEGER" -> Integer.parseInt(trimmed);
            case "LONG" -> Long.parseLong(trimmed);
            case "FLOAT" -> Float.parseFloat(trimmed);
            case "TIMESTAMP" -> Timestamp.valueOf(trimmed);
            default -> value;
        };
    }

    private static String unifiedType(int sqlType) {
        return switch (sqlType) {
            case Types.BOOLEAN, Types.BIT, Types.TINYINT -> "BOOLEAN";
            case Types.INTEGER, Types.SMALLINT -> "INTEGER";
            case Types.BIGINT -> "LONG";
            case Types.FLOAT, Types.REAL, Types.DOUBLE, Types.DECIMAL, Types.NUMERIC -> "FLOAT";
            case Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE, Types.DATE, Types.TIME -> "TIMESTAMP";
            default -> "STRING";
        };
    }
}
