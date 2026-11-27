package cn.lunadeer.dominion.cache;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * R23: the tree is still published as a copy-on-write list, but it must be built without the
 * quadratic growth of inserting into a copy-on-write list one element at a time.
 */
class DominionNodeBuildTest {

    @Test
    void buildsOneNodePerDominionInOrder() {
        CopyOnWriteArrayList<DominionDTO> source = new CopyOnWriteArrayList<>();
        source.add(dominion(1));
        source.add(dominion(2));
        source.add(dominion(3));

        CopyOnWriteArrayList<DominionNode> nodes = DominionNode.BuildNodeTree(source);

        assertInstanceOf(CopyOnWriteArrayList.class, nodes,
                "readers expect the published snapshot to stay copy-on-write");
        assertEquals(List.of(1, 2, 3), nodes.stream().map(DominionNode::getDominionId).toList());
    }

    @Test
    void buildsAnEmptyTreeFromAnEmptyList() {
        assertEquals(0, DominionNode.BuildNodeTree(new CopyOnWriteArrayList<>()).size());
    }

    @Test
    void handlesALargeServerWithoutLosingNodes() {
        CopyOnWriteArrayList<DominionDTO> source = new CopyOnWriteArrayList<>();
        for (int id = 0; id < 5000; id++) {
            source.add(dominion(id));
        }

        CopyOnWriteArrayList<DominionNode> nodes = DominionNode.BuildNodeTree(source);

        assertEquals(5000, nodes.size());
        assertEquals(4999, nodes.get(4999).getDominionId());
    }

    private DominionDTO dominion(int id) {
        DominionDTO dominion = mock(DominionDTO.class);
        when(dominion.getId()).thenReturn(id);
        return dominion;
    }
}
