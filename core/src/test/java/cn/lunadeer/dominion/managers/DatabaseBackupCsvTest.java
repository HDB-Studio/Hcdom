package cn.lunadeer.dominion.managers;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DatabaseBackupCsvTest {

    @Test
    void quotedCommasQuotesAndNewlinesSurviveParsing() {
        String content = "id,message\n"
                + "INTEGER,TEXT\n"
                + "1,\"中文,逗号\"\n"
                + "2,\"带\"\"引号\"\"\"\n"
                + "3,\"多\n行\"\n";

        List<List<String>> records = DatabaseBackupManager.parseCsv(content);

        assertEquals(5, records.size());
        assertEquals(List.of("1", "中文,逗号"), records.get(2));
        assertEquals(List.of("2", "带\"引号\""), records.get(3));
        assertEquals(List.of("3", "多\n行"), records.get(4));
    }

    @Test
    void trailingNewlineDoesNotCreateAnEmptyRecord() {
        List<List<String>> records = DatabaseBackupManager.parseCsv("a,b\n1,2\n");

        assertEquals(2, records.size());
        assertEquals(List.of("1", "2"), records.get(1));
    }
}
