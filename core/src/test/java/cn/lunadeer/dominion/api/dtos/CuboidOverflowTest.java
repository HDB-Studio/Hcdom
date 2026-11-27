package cn.lunadeer.dominion.api.dtos;

import cn.lunadeer.dominion.events.dominion.modify.DominionReSizeEvent;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * R19: a resize must never wrap around into the opposite direction, and an oversized request
 * must be rejected instead of producing a bogus cuboid.
 */
class CuboidOverflowTest {

    @Test
    void boundaryMoveRejectsCoordinatesOutsideTheIntegerRange() {
        CuboidDTO cuboid = new CuboidDTO(0, 0, 0, 32, 64, 32);

        // 16 + 2_147_483_632 wraps to a negative int if the arithmetic stays in int.
        assertThrows(IllegalArgumentException.class, () -> cuboid.addEast(2_147_483_632));
        assertEquals(32, cuboid.x2(), "a rejected move must leave the cuboid untouched");
    }

    @Test
    void normalBoundaryMovesStillWork() {
        CuboidDTO cuboid = new CuboidDTO(0, 0, 0, 32, 64, 32);

        cuboid.addEast(16);
        assertEquals(48, cuboid.x2());

        cuboid.addWest(16);
        assertEquals(-16, cuboid.x1());
    }

    @Test
    void contractingBelowTheMinimumExtentIsClamped() {
        CuboidDTO cuboid = new CuboidDTO(0, 0, 0, 32, 64, 32);

        cuboid.addEast(-64);
        assertEquals(1, cuboid.x2(), "the cuboid must keep at least one coordinate unit");
    }

    @Test
    void resizeEventRejectsASizeThatOverflowsBlockCoordinates() {
        CommandSender operator = mock(CommandSender.class);
        DominionDTO dominion = mock(DominionDTO.class);
        when(dominion.getCuboid()).thenReturn(new CuboidDTO(0, 0, 0, 32, 64, 32));

        DominionReSizeEvent event = new DominionReSizeEvent(operator, dominion,
                DominionReSizeEvent.TYPE.EXPAND, DominionReSizeEvent.DIRECTION.EAST, 268_435_455);

        assertThrows(IllegalArgumentException.class, event::getNewCuboid);
    }

    @Test
    void resizeEventAppliesAValidExpansion() {
        CommandSender operator = mock(CommandSender.class);
        DominionDTO dominion = mock(DominionDTO.class);
        when(dominion.getCuboid()).thenReturn(new CuboidDTO(0, 0, 0, 32, 64, 32));

        DominionReSizeEvent event = new DominionReSizeEvent(operator, dominion,
                DominionReSizeEvent.TYPE.EXPAND, DominionReSizeEvent.DIRECTION.EAST, 2);

        assertEquals(64, event.getNewCuboid().x2());
        assertEquals(32, dominion.getCuboid().x2(), "the event must not mutate the dominion cuboid");
    }

    @Test
    void constructorCopiesTheCallerArray() {
        int[] pos1 = {0, 0, 0};
        int[] pos2 = {16, 16, 16};
        CuboidDTO cuboid = new CuboidDTO(pos1, pos2);

        pos1[0] = 999;
        pos2[0] = 999;

        assertEquals(0, cuboid.x1());
        assertEquals(16, cuboid.x2());
    }
}
