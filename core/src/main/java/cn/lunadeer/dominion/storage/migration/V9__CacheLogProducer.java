package cn.lunadeer.dominion.storage.migration;

import cn.lunadeer.dominion.storage.DatabaseType;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;

/**
 * Records which server produced a cache update log.
 * <p>
 * {@code server_id} is the server that owns the changed entity; the producer can be a
 * different server. Acknowledgements are written for the producer, and consumers (including
 * the owning server) refresh the cache selected by {@code server_id}.
 */
public class V9__CacheLogProducer extends AbstractJavaMigration {

    public V9__CacheLogProducer(DatabaseType type) {
        super(type);
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        String table = "cache_update_log";
        if (!tableExists(connection, table)) {
            return;
        }
        addColumnIfMissing(connection, table, "producer_server_id INT NOT NULL DEFAULT 0");
        // Existing rows were produced by the owner under the old model.
        execute(connection, "UPDATE " + table + " SET producer_server_id = server_id WHERE producer_server_id = 0");
    }
}
