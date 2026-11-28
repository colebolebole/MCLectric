package dev.mclectric.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GridGraphTest {

    @Test
    void damagedSaveLoadsWhatItCanInsteadOfFailing() {
        Node pole = Node.pole(new BlockKey("w", 0, 64, 0));
        Node clash = Node.pole(new BlockKey("w", 0, 64, 0)); // same block as pole
        Node t = Node.transformer(new BlockKey("w", 5, 64, 0), 230, 7200, 25);
        Link good = Link.create(pole, t, -1, CableType.OVERHEAD);
        Link dangling = Link.create(clash, t, -1, CableType.OVERHEAD);

        GridGraph.Data data = new GridGraph.Data();
        data.nodes.add(pole);
        data.nodes.add(clash);
        data.nodes.add(null);
        data.nodes.add(t);
        data.links.add(good);
        data.links.add(good); // repeated
        data.links.add(dangling);

        GridGraph g = assertDoesNotThrow(() -> GridGraph.fromData("w", data));
        assertEquals(2, g.nodes().size(), "the clashing node is skipped");
        assertEquals(1, g.links().size(), "repeated and dangling links are skipped");
        assertTrue(g.linkBetween(pole.id(), t.id()).isPresent());
    }
}
