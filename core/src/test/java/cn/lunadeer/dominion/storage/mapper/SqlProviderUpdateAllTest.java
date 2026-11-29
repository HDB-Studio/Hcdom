package cn.lunadeer.dominion.storage.mapper;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SqlProviderUpdateAllTest {

    @Test
    void buildsAnUpdateThatSkipsUnchangedRows() {
        Map<String, Object> params = new HashMap<>();
        params.put("table", "dominion");
        params.put("column", "animal_spawn");
        params.put("value", true);

        assertEquals("UPDATE dominion SET animal_spawn = #{value}"
                        + " WHERE animal_spawn IS NULL OR animal_spawn <> #{value}",
                new SqlProvider().updateAllChanged(params));
    }

    @Test
    void rejectsUnknownTablesAndUnsafeColumns() {
        Map<String, Object> params = new HashMap<>();
        params.put("table", "not_a_table");
        params.put("column", "animal_spawn");
        params.put("value", true);
        assertThrows(IllegalArgumentException.class, () -> new SqlProvider().updateAllChanged(params));

        Map<String, Object> unsafe = new HashMap<>();
        unsafe.put("table", "dominion");
        unsafe.put("column", "animal_spawn; DROP TABLE dominion");
        unsafe.put("value", true);
        assertThrows(IllegalArgumentException.class, () -> new SqlProvider().updateAllChanged(unsafe));
    }
}
