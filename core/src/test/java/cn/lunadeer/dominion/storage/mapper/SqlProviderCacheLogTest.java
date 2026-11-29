package cn.lunadeer.dominion.storage.mapper;

import cn.lunadeer.dominion.storage.DatabaseType;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Cross-server cache logs must be consumable by the owning server and cleaned up by producer.
 */
class SqlProviderCacheLogTest {

    private final SqlProvider provider = new SqlProvider();

    @Test
    void unconsumedLogsDoNotExcludeTheOwningServer() {
        Map<String, Object> params = new HashMap<>();
        params.put("logTable", "cache_update_log");
        params.put("ackTable", "cache_update_ack");

        String sql = provider.selectUnconsumedLogs(params);

        assertFalse(sql.contains("server_id !="),
                "a server must consume logs produced for the dominion it owns");
        assertTrue(sql.contains("NOT IN"), "already acknowledged logs stay excluded");
    }

    @Test
    void cleanupUsesTheProducerColumnAndGroupsTheOrCondition() {
        Map<String, Object> params = new HashMap<>();
        params.put("logTable", "cache_update_log");
        params.put("ackTable", "cache_update_ack");
        params.put("serverInfoTable", "server_info");
        params.put("maxAgeMinutes", 60);
        params.put("databaseType", DatabaseType.SQLITE);

        String sql = provider.selectFullyConsumedLogs(params);

        assertTrue(sql.contains("WHERE l.producer_server_id = #{producerServerId}"),
                "cleanup must be scoped to logs this server produced");
        assertTrue(sql.contains("datetime('now', '-60 minutes')"),
                "SQLite has neither NOW() nor INTERVAL, so it needs its own expression");
        assertTrue(sql.contains("OR l.created_at < "),
                "the expiry branch must be part of the producer-scoped condition");
    }

    @Test
    void expiredLogsUseTheDialectExpression() {
        Map<String, Object> params = new HashMap<>();
        params.put("logTable", "cache_update_log");
        params.put("ackTable", "cache_update_ack");
        params.put("serverInfoTable", "server_info");
        params.put("maxAgeMinutes", 15);

        params.put("databaseType", DatabaseType.PGSQL);
        assertTrue(provider.selectFullyConsumedLogs(params)
                .contains("NOW() - INTERVAL '15 MINUTE'"));

        params.put("databaseType", DatabaseType.MYSQL);
        assertTrue(provider.selectFullyConsumedLogs(params)
                .contains("NOW() - INTERVAL 15 MINUTE"));
    }
}
