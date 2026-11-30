package sk.uniba.fmph.dcs.power_grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

import sk.uniba.fmph.dcs.power_grid.ConnectionsImpl.Edge;

/** MapGraph exposes zone edges and connectivity; ConnectionsImpl prices the returned edges. */
public class MapGraphTest {

    private static final Set<Integer> GERMANY_AREAS = Set.of(1, 2, 3, 4, 5, 6);
    private static final Set<Integer> USA_AREAS = Set.of(1, 2, 3, 4, 5, 6);

    @Test
    public void selectedZoneKeepsOnlyInternalEdgesAndCrossAreaEdgesWhenBothAreasAreChosen() {
        final MapGraph germany = MapGraph.germany();
        final List<Edge> zone = germany.edgesForAreas(Set.of(1));
        final Set<String> cities = new HashSet<>();
        for (final Edge edge : zone) {
            cities.add(edge.cityA());
            cities.add(edge.cityB());
        }

        assertTrue(cities.contains("hamburg"));
        assertTrue(zone.stream().noneMatch(edge -> "berlin".equals(edge.cityA()) || "berlin".equals(edge.cityB())));
        assertTrue(germany.edgesForAreas(Set.of(1, 2)).stream()
                .anyMatch(edge -> "hamburg".equals(edge.cityA()) && "schwerin".equals(edge.cityB())));
        assertEquals("germany", germany.name());
    }

    @Test
    public void fullMapHasUniqueNonNegativeEdges() {
        final MapGraph usa = MapGraph.usa();
        final List<Edge> edges = usa.edgesForAreas(USA_AREAS);

        assertFalse(edges.isEmpty());
        assertEquals(edges.size(), edges.stream().distinct().count());
        assertTrue(edges.stream().allMatch(edge -> edge.cost() >= 0));
    }

    @Test
    public void germanyUsesRechargedCitiesAndCosts() {
        final MapGraph germany = MapGraph.germany();
        final List<Edge> edges = germany.edgesForAreas(GERMANY_AREAS);
        final Set<String> cities = new HashSet<>();
        for (final Edge edge : edges) {
            cities.add(edge.cityA());
            cities.add(edge.cityB());
        }

        assertEquals(83, edges.size());
        assertTrue(cities.containsAll(Set.of("mainz", "stralsund", "luebeck", "nuernberg", "osnabrueck")));
        assertFalse(cities.contains("torgelow"));
        assertFalse(cities.contains("wiesbaden"));
        assertTrue(hasEdge(edges, "dortmund", "essen", 5));
        assertTrue(hasEdge(edges, "mannheim", "saarbruecken", 16));
    }

    @Test
    public void usaUsesRechargedCitiesAndCosts() {
        final MapGraph usa = MapGraph.usa();
        final List<Edge> edges = usa.edgesForAreas(USA_AREAS);
        final Set<String> cities = new HashSet<>();
        for (final Edge edge : edges) {
            cities.add(edge.cityA());
            cities.add(edge.cityB());
        }

        assertEquals(86, edges.size());
        assertTrue(cities.containsAll(Set.of("boise", "phoenix", "newyork", "knoxville", "jacksonville")));
        assertFalse(cities.contains("vancouver"));
        assertFalse(cities.contains("juarez"));
        assertTrue(hasEdge(edges, "seattle", "portland", 3));
        assertTrue(hasEdge(edges, "cheyenne", "denver", 0));
        assertTrue(hasEdge(edges, "newyork", "philadelphia", 0));
    }

    @Test
    public void cityWithoutEdgesMakesItsAreaDisconnected() {
        final MapGraph graph = new MapGraph("test", Map.of(1, Set.of("a"), 2, Set.of("b")), List.of());

        assertTrue(graph.edgesForAreas(Set.of(1, 2)).isEmpty());
        assertFalse(graph.areasAreConnected(Set.of(1, 2)));
    }

    @Test
    public void unknownAreaNumberIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> MapGraph.germany().edgesForAreas(Set.of(7)));
        assertThrows(IllegalArgumentException.class, () -> MapGraph.usa().areasAreConnected(Set.of(0)));
    }

    /**
     * Matches an undirected edge with the given cost.
     *
     * @param edges
     *            the edges to search
     * @param a
     *            one endpoint city
     * @param b
     *            the other endpoint city
     * @param cost
     *            the required connection cost
     *
     * @return {@code true} if a matching edge exists
     */
    private static boolean hasEdge(final List<Edge> edges, final String a, final String b, final int cost) {
        return edges.stream()
                .anyMatch(edge -> edge.cost() == cost && ((a.equals(edge.cityA()) && b.equals(edge.cityB()))
                        || (b.equals(edge.cityA()) && a.equals(edge.cityB()))));
    }
}
