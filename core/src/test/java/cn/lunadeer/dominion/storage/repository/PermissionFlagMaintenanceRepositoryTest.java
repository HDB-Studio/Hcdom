package cn.lunadeer.dominion.storage.repository;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PermissionFlagMaintenanceRepositoryTest {

    @Test
    void environmentFlagsOnlyTouchTheDominionTable() {
        assertEquals(List.of("dominion"),
                PermissionFlagMaintenanceRepository.targetTables(Flags.ANIMAL_SPAWN));
    }

    @Test
    void privilegeFlagsTouchEveryStoredScope() {
        assertEquals(List.of("dominion", "dominion_member", "dominion_group", "privilege_template"),
                PermissionFlagMaintenanceRepository.targetTables(Flags.MOVE));
    }
}
