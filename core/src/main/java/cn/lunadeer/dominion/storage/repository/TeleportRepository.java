package cn.lunadeer.dominion.storage.repository;

import java.sql.SQLException;
import java.util.UUID;

import static cn.lunadeer.dominion.storage.DatabaseSchema.*;

public class TeleportRepository extends RepositorySupport {

    /**
     * A pending cross-server teleport request.
     *
     * @param dominionId  the target dominion
     * @param requestedAt epoch millis when the request was accepted
     */
    public record TeleportRequest(Integer dominionId, long requestedAt) {
    }

    public static TeleportRequest getRequest(UUID uuid) throws SQLException {
        return sql((session, mapper) -> {
            var rows = mapper.selectWhere(TP_CACHE, TP_UUID, uuid.toString());
            if (rows == null || rows.isEmpty()) return null;
            var row = rows.get(0);
            Integer dominionId = toInteger(value(row, TP_DOM_ID));
            if (dominionId == null) return null;
            Object createdAt = value(row, TP_CREATED_AT);
            long requestedAt = createdAt instanceof Number number ? number.longValue() : 0L;
            return new TeleportRequest(dominionId, requestedAt);
        });
    }

    public static void delete(UUID uuid) throws SQLException {
        sql((session, mapper) -> mapper.deleteWhere(TP_CACHE, TP_UUID, uuid.toString()));
    }

    public static void upsert(UUID uuid, Integer dominionId, long requestedAt) throws SQLException {
        sql((session, mapper) -> mapper.upsertTeleport(uuid.toString(), dominionId, requestedAt, databaseType()));
    }
}
