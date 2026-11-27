package cn.lunadeer.dominion.storage.repository;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static cn.lunadeer.dominion.storage.DatabaseSchema.*;

/**
 * Persistence for the economy operation ledger.
 * <p>
 * The ledger is the durable evidence of every money movement: a row is written before the
 * economy provider is called and its status is updated afterwards. Rows that never reach a
 * terminal status are reported at startup for manual reconciliation.
 */
public class EconomyOperationRepository extends RepositorySupport {

    public record OperationRow(String operationId, String kind, UUID playerUuid, Integer dominionId,
                               long chunks, double amount, String status, String detail) {
    }

    public static void insert(String operationId, String kind, UUID playerUuid, Integer dominionId,
                              long chunks, double amount, String status) throws SQLException {
        sql((session, mapper) -> {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put(ECO_OPERATION_ID, operationId);
            values.put(ECO_KIND, kind);
            values.put(ECO_PLAYER_UUID, playerUuid.toString());
            values.put(ECO_DOMINION_ID, dominionId);
            values.put(ECO_CHUNKS, chunks);
            values.put(ECO_AMOUNT, amount);
            values.put(ECO_STATUS, status);
            mapper.insert(identifier(ECONOMY_OPERATION), values);
            return null;
        });
    }

    public static void updateStatus(String operationId, String status, String detail) throws SQLException {
        sql((session, mapper) -> {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put(ECO_STATUS, status);
            values.put(ECO_DETAIL, detail);
            mapper.updateColumns(identifier(ECONOMY_OPERATION), ECO_OPERATION_ID, operationId, values);
            return null;
        });
    }

    public static void updateDominion(String operationId, Integer dominionId) throws SQLException {
        sql((session, mapper) -> {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put(ECO_DOMINION_ID, dominionId);
            mapper.updateColumns(identifier(ECONOMY_OPERATION), ECO_OPERATION_ID, operationId, values);
            return null;
        });
    }

    public static OperationRow select(String operationId) throws SQLException {
        return sql((session, mapper) -> {
            List<Map<String, Object>> rows = mapper.selectWhere(identifier(ECONOMY_OPERATION),
                    ECO_OPERATION_ID, operationId);
            return rows == null || rows.isEmpty() ? null : read(rows.get(0));
        });
    }

    public static List<OperationRow> selectByStatus(String status) throws SQLException {
        return sql((session, mapper) -> {
            List<Map<String, Object>> rows = mapper.selectWhere(identifier(ECONOMY_OPERATION), ECO_STATUS, status);
            List<OperationRow> result = new ArrayList<>();
            if (rows != null) {
                for (Map<String, Object> row : rows) {
                    result.add(read(row));
                }
            }
            return result;
        });
    }

    private static OperationRow read(Map<String, Object> row) {
        Object amount = value(row, ECO_AMOUNT);
        Object chunks = value(row, ECO_CHUNKS);
        Object dominionId = value(row, ECO_DOMINION_ID);
        return new OperationRow(
                string(row, ECO_OPERATION_ID),
                string(row, ECO_KIND),
                UUID.fromString(string(row, ECO_PLAYER_UUID)),
                dominionId == null ? null : toInteger(dominionId),
                chunks instanceof Number number ? number.longValue() : 0L,
                amount instanceof Number number ? number.doubleValue() : 0.0,
                string(row, ECO_STATUS),
                string(row, ECO_DETAIL)
        );
    }
}
