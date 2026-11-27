package cn.lunadeer.dominion.storage.migration;

import cn.lunadeer.dominion.storage.DatabaseType;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;

/**
 * Adds a creation timestamp to {@code tp_cache} so a pending cross-server teleport request
 * can expire instead of firing on some later login.
 * <p>
 * Existing rows get {@code 0}, which is treated as already expired: their real age is
 * unknown, and firing an old request is worse than dropping it.
 */
public class V6__TeleportRequestExpiry extends AbstractJavaMigration {

    public V6__TeleportRequestExpiry(DatabaseType type) {
        super(type);
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        if (!tableExists(connection, "tp_cache")) return;
        addColumnIfMissing(connection, "tp_cache", "created_at BIGINT NOT NULL DEFAULT 0");
    }
}
