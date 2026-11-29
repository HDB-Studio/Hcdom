package cn.lunadeer.dominion.misc;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the command contract of the {@code enabled} option in {@code permissions.yml}.
 * A disabled flag is hidden from the menu and its command entry must stay unusable,
 * including after a live configuration reload.
 */
class ConvertsFlagEnableTest {

    @Test
    void enabledEnvFlagCanBeUsedByCommands() {
        boolean previous = Flags.ANIMAL_SPAWN.getEnable();
        try {
            Flags.ANIMAL_SPAWN.setEnable(true);
            assertSame(Flags.ANIMAL_SPAWN, Converts.toEnvFlag(Flags.ANIMAL_SPAWN.getFlagName()));
        } finally {
            Flags.ANIMAL_SPAWN.setEnable(previous);
        }
    }

    @Test
    void disabledEnvFlagIsRejectedByCommands() {
        boolean previous = Flags.ANIMAL_SPAWN.getEnable();
        try {
            Flags.ANIMAL_SPAWN.setEnable(false);
            DominionException exception = assertThrows(DominionException.class,
                    () -> Converts.toEnvFlag(Flags.ANIMAL_SPAWN.getFlagName()));
            assertTrue(exception.getMessage().contains(Flags.ANIMAL_SPAWN.getFlagName()));
            assertTrue(exception.getMessage().contains("disabled"));
        } finally {
            Flags.ANIMAL_SPAWN.setEnable(previous);
        }
    }

    @Test
    void enabledPriFlagCanBeUsedByCommands() {
        boolean previous = Flags.CHEST.getEnable();
        try {
            Flags.CHEST.setEnable(true);
            assertSame(Flags.CHEST, Converts.toPriFlag(Flags.CHEST.getFlagName()));
        } finally {
            Flags.CHEST.setEnable(previous);
        }
    }

    @Test
    void disabledPriFlagIsRejectedByCommands() {
        boolean previous = Flags.CHEST.getEnable();
        try {
            Flags.CHEST.setEnable(false);
            DominionException exception = assertThrows(DominionException.class,
                    () -> Converts.toPriFlag(Flags.CHEST.getFlagName()));
            assertTrue(exception.getMessage().contains(Flags.CHEST.getFlagName()));
            assertTrue(exception.getMessage().contains("disabled"));
        } finally {
            Flags.CHEST.setEnable(previous);
        }
    }

    @Test
    void reEnablingTakesEffectWithoutAnyCache() {
        boolean previous = Flags.ANIMAL_SPAWN.getEnable();
        try {
            Flags.ANIMAL_SPAWN.setEnable(false);
            assertThrows(DominionException.class,
                    () -> Converts.toEnvFlag(Flags.ANIMAL_SPAWN.getFlagName()));
            // A configuration reload flips the same live flag instance back on.
            Flags.ANIMAL_SPAWN.setEnable(true);
            assertDoesNotThrow(() -> Converts.toEnvFlag(Flags.ANIMAL_SPAWN.getFlagName()));
        } finally {
            Flags.ANIMAL_SPAWN.setEnable(previous);
        }
    }
}
