package sk.uniba.fmph.dcs.power_grid;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Static data for an official Power Grid map: city sets per area and the list of direct connections.
 * <p>
 * The class answers only two game questions: which edges exist in a chosen zone and whether that zone is one connected
 * network. It does not build networks or price paths; setup turns the chosen edges into a {@link ConnectionsImpl},
 * which owns connection-cost calculation.
 * </p>
 * <p>
 * Areas are numbered from 1 in the order of the city data: Germany uses green, brown, yellow, red, cyan, purple; the
 * USA uses purple, cyan, red, yellow, brown, green. A city belongs to one area, but an edge may cross a boundary; an
 * edge is kept only when both endpoints are selected.
 * </p>
 * MapGraph is considered a setup helper to Connections---their implementations are intertwined; ConnectionsImpl.Edge is
 * used, the dependency is by design
 */
public final class MapGraph {

    private static final MapGraph GERMANY = new MapGraph("germany",
            Map.of(1, Set.of("flensburg", "kiel", "hamburg", "hannover", "bremen", "wilhelmshaven", "cuxhaven"), 2,
                    Set.of("luebeck", "rostock", "schwerin", "stralsund", "magdeburg", "berlin", "frankfurt_oder"), 3,
                    Set.of("halle", "leipzig", "dresden", "erfurt", "fulda", "wuerzburg", "nuernberg"), 4,
                    Set.of("osnabrueck", "muenster", "essen", "duisburg", "dortmund", "duesseldorf", "kassel"), 5,
                    Set.of("aachen", "koeln", "trier", "mainz", "frankfurt", "saarbruecken", "mannheim"), 6,
                    Set.of("freiburg", "stuttgart", "konstanz", "augsburg", "regensburg", "muenchen", "passau")),
            List.of(edge("flensburg", "kiel", 4), edge("kiel", "hamburg", 8), edge("kiel", "luebeck", 4),
                    edge("hamburg", "hannover", 17), edge("hamburg", "bremen", 11), edge("hamburg", "cuxhaven", 11),
                    edge("hamburg", "luebeck", 6), edge("hamburg", "schwerin", 8), edge("bremen", "wilhelmshaven", 11),
                    edge("bremen", "hannover", 10), edge("bremen", "cuxhaven", 8), edge("bremen", "osnabrueck", 11),
                    edge("hannover", "schwerin", 19), edge("hannover", "magdeburg", 15), edge("hannover", "erfurt", 19),
                    edge("hannover", "osnabrueck", 16), edge("hannover", "kassel", 15),
                    edge("wilhelmshaven", "osnabrueck", 14), edge("luebeck", "schwerin", 6),
                    edge("schwerin", "rostock", 6), edge("schwerin", "stralsund", 19), edge("schwerin", "berlin", 18),
                    edge("schwerin", "magdeburg", 16), edge("stralsund", "rostock", 19),
                    edge("stralsund", "berlin", 15), edge("berlin", "magdeburg", 10),
                    edge("berlin", "frankfurt_oder", 6), edge("berlin", "halle", 17), edge("magdeburg", "halle", 11),
                    edge("frankfurt_oder", "leipzig", 21), edge("frankfurt_oder", "dresden", 16),
                    edge("halle", "leipzig", 0), edge("leipzig", "dresden", 13), edge("erfurt", "halle", 6),
                    edge("erfurt", "dresden", 19), edge("erfurt", "nuernberg", 21), edge("erfurt", "fulda", 13),
                    edge("erfurt", "kassel", 15), edge("fulda", "wuerzburg", 11), edge("fulda", "kassel", 8),
                    edge("fulda", "frankfurt", 8), edge("wuerzburg", "nuernberg", 8),
                    edge("wuerzburg", "frankfurt", 13), edge("wuerzburg", "mannheim", 10),
                    edge("wuerzburg", "stuttgart", 12), edge("wuerzburg", "augsburg", 19),
                    edge("nuernberg", "augsburg", 18), edge("nuernberg", "regensburg", 12),
                    edge("osnabrueck", "muenster", 7), edge("osnabrueck", "kassel", 20), edge("muenster", "essen", 6),
                    edge("muenster", "dortmund", 2), edge("essen", "duisburg", 0), edge("essen", "duesseldorf", 2),
                    edge("essen", "dortmund", 5), edge("dortmund", "kassel", 18), edge("dortmund", "koeln", 10),
                    edge("dortmund", "frankfurt", 20), edge("kassel", "frankfurt", 13),
                    edge("duesseldorf", "aachen", 9), edge("duesseldorf", "koeln", 4), edge("aachen", "koeln", 7),
                    edge("aachen", "trier", 19), edge("trier", "koeln", 20), edge("trier", "mainz", 18),
                    edge("trier", "saarbruecken", 11), edge("mainz", "frankfurt", 0), edge("mainz", "koeln", 21),
                    edge("mainz", "saarbruecken", 10), edge("mainz", "mannheim", 11),
                    edge("mannheim", "saarbruecken", 16), edge("mannheim", "stuttgart", 6),
                    edge("stuttgart", "saarbruecken", 17), edge("stuttgart", "freiburg", 16),
                    edge("stuttgart", "konstanz", 16), edge("stuttgart", "augsburg", 15),
                    edge("konstanz", "freiburg", 14), edge("konstanz", "augsburg", 17),
                    edge("regensburg", "augsburg", 13), edge("regensburg", "muenchen", 10),
                    edge("regensburg", "passau", 12), edge("augsburg", "muenchen", 6), edge("passau", "muenchen", 14)));

    private static final MapGraph USA = new MapGraph("usa",
            Map.of(1, Set.of("seattle", "portland", "boise", "billings", "cheyenne", "denver", "omaha"), 2,
                    Set.of("sanfrancisco", "losangeles", "sandiego", "lasvegas", "saltlakecity", "phoenix", "santafe"),
                    3, Set.of("kansascity", "oklahomacity", "dallas", "houston", "memphis", "birmingham", "neworleans"),
                    4, Set.of("fargo", "duluth", "minneapolis", "chicago", "stlouis", "cincinnati", "knoxville"), 5,
                    Set.of("detroit", "buffalo", "pittsburgh", "boston", "newyork", "philadelphia", "washington"), 6,
                    Set.of("norfolk", "raleigh", "atlanta", "savannah", "jacksonville", "tampa", "miami")),
            List.of(edge("seattle", "portland", 3), edge("seattle", "boise", 12), edge("seattle", "billings", 9),
                    edge("portland", "boise", 13), edge("portland", "sanfrancisco", 24), edge("boise", "billings", 12),
                    edge("boise", "sanfrancisco", 23), edge("boise", "saltlakecity", 8),
                    edge("billings", "cheyenne", 9), edge("billings", "fargo", 17), edge("billings", "minneapolis", 18),
                    edge("cheyenne", "denver", 0), edge("cheyenne", "omaha", 14), edge("cheyenne", "minneapolis", 18),
                    edge("denver", "saltlakecity", 21), edge("denver", "santafe", 13), edge("denver", "kansascity", 16),
                    edge("omaha", "kansascity", 5), edge("omaha", "minneapolis", 8), edge("omaha", "chicago", 12),
                    edge("sanfrancisco", "losangeles", 9), edge("sanfrancisco", "lasvegas", 14),
                    edge("sanfrancisco", "saltlakecity", 27), edge("losangeles", "sandiego", 3),
                    edge("losangeles", "lasvegas", 9), edge("sandiego", "lasvegas", 9), edge("sandiego", "phoenix", 14),
                    edge("lasvegas", "saltlakecity", 18), edge("lasvegas", "phoenix", 15),
                    edge("lasvegas", "santafe", 27), edge("saltlakecity", "santafe", 28),
                    edge("phoenix", "santafe", 18), edge("santafe", "kansascity", 16),
                    edge("santafe", "oklahomacity", 15), edge("santafe", "dallas", 16), edge("santafe", "houston", 20),
                    edge("kansascity", "oklahomacity", 8), edge("kansascity", "memphis", 12),
                    edge("kansascity", "chicago", 8), edge("kansascity", "stlouis", 6),
                    edge("oklahomacity", "dallas", 3), edge("oklahomacity", "memphis", 14),
                    edge("dallas", "houston", 5), edge("dallas", "memphis", 12), edge("dallas", "neworleans", 12),
                    edge("houston", "neworleans", 8), edge("memphis", "birmingham", 6),
                    edge("memphis", "neworleans", 7), edge("memphis", "stlouis", 7),
                    edge("birmingham", "neworleans", 11), edge("birmingham", "atlanta", 3),
                    edge("birmingham", "jacksonville", 9), edge("neworleans", "jacksonville", 16),
                    edge("fargo", "duluth", 6), edge("fargo", "minneapolis", 6), edge("duluth", "minneapolis", 5),
                    edge("duluth", "chicago", 12), edge("duluth", "detroit", 15), edge("minneapolis", "chicago", 8),
                    edge("chicago", "stlouis", 10), edge("chicago", "cincinnati", 7), edge("chicago", "detroit", 7),
                    edge("stlouis", "cincinnati", 12), edge("stlouis", "atlanta", 12),
                    edge("cincinnati", "knoxville", 6), edge("cincinnati", "detroit", 4),
                    edge("cincinnati", "pittsburgh", 7), edge("knoxville", "atlanta", 5),
                    edge("knoxville", "raleigh", 11), edge("detroit", "buffalo", 7), edge("detroit", "pittsburgh", 6),
                    edge("buffalo", "pittsburgh", 7), edge("buffalo", "newyork", 8),
                    edge("pittsburgh", "washington", 6), edge("pittsburgh", "raleigh", 7), edge("boston", "newyork", 3),
                    edge("newyork", "philadelphia", 0), edge("philadelphia", "washington", 3),
                    edge("washington", "norfolk", 5), edge("norfolk", "raleigh", 3), edge("raleigh", "atlanta", 7),
                    edge("raleigh", "savannah", 7), edge("atlanta", "savannah", 7), edge("savannah", "jacksonville", 0),
                    edge("jacksonville", "tampa", 4), edge("tampa", "miami", 4)));

    private final String name;
    private final Map<Integer, Set<String>> areas;
    private final List<ConnectionsImpl.Edge> edges;

    /**
     * Creates a map from area city sets and its master edge list.
     *
     * @param name
     *            name reported in game state
     * @param areas
     *            consecutive area numbers mapped to their city ids
     * @param edges
     *            every direct connection on the map
     */
    public MapGraph(final String name, final Map<Integer, Set<String>> areas, final List<ConnectionsImpl.Edge> edges) {
        this.name = Objects.requireNonNull(name, "name");
        this.areas = copyAreas(Objects.requireNonNull(areas, "areas"));
        this.edges = List.copyOf(Objects.requireNonNull(edges, "edges"));
        validate();
    }

    /**
     * Returns the official German map.
     *
     * @return shared immutable map data
     */
    public static MapGraph germany() {
        return GERMANY;
    }

    /**
     * Returns the official USA map.
     *
     * @return shared immutable map data
     */
    public static MapGraph usa() {
        return USA;
    }

    /**
     * Returns the map name used in game state.
     *
     * @return map name
     */
    public String name() {
        return name;
    }

    /**
     * Selects the connections available in a playing zone.
     * <p>
     * The zone is the union of the chosen areas' cities. A master edge is kept only when both of its endpoints are in
     * that union, so cross-area edges survive while outside edges do not.
     * </p>
     *
     * @param selectedAreas
     *            1-based area numbers chosen for the game
     *
     * @return unmodifiable master edges restricted to the zone
     */
    public List<ConnectionsImpl.Edge> edgesForAreas(final Set<Integer> selectedAreas) {
        return edgesWithin(selectedCities(selectedAreas));
    }

    /**
     * Checks that every city in the selected areas belongs to one network.
     * <p>
     * This deliberately starts from the city sets, not just from edge endpoints: a city with no edges is still in the
     * zone and must make it disconnected.
     * </p>
     *
     * @param selectedAreas
     *            1-based area numbers chosen for the game
     *
     * @return {@code true} when the zone is connected (the empty zone counts as connected)
     */
    public boolean areasAreConnected(final Set<Integer> selectedAreas) {
        final Set<String> cities = selectedCities(selectedAreas);
        if (cities.isEmpty()) {
            return true;
        }

        final Map<String, Set<String>> adjacency = new HashMap<>();
        for (final String city : cities) {
            adjacency.put(city, new HashSet<>());
        }
        for (final ConnectionsImpl.Edge edge : edgesWithin(cities)) {
            adjacency.get(edge.cityA()).add(edge.cityB());
            adjacency.get(edge.cityB()).add(edge.cityA());
        }

        final String start = cities.iterator().next();
        final Set<String> seen = new HashSet<>();
        final ArrayDeque<String> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            for (final String next : adjacency.get(queue.remove())) {
                if (seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return seen.size() == cities.size();
    }

    /**
     * Copies area sets so callers cannot change map data after construction.
     *
     * @param source
     *            area mapping supplied by the caller
     *
     * @return immutable area mapping
     */
    private static Map<Integer, Set<String>> copyAreas(final Map<Integer, Set<String>> source) {
        final Map<Integer, Set<String>> copy = new HashMap<>();
        source.forEach((number, cities) -> copy.put(number, Set.copyOf(cities)));
        return Map.copyOf(copy);
    }

    /**
     * Validates the shape of the static data before it is used in setup.
     */
    private void validate() {
        for (int number = 1; number <= areas.size(); number++) {
            if (!areas.containsKey(number)) {
                throw new IllegalArgumentException("Missing area " + number);
            }
            if (areas.get(number).isEmpty()) {
                throw new IllegalArgumentException("Area " + number + " has no cities");
            }
        }

        final Set<String> allCities = new HashSet<>();
        areas.values().forEach(allCities::addAll);
        for (final ConnectionsImpl.Edge edge : edges) {
            if (!allCities.contains(edge.cityA()) || !allCities.contains(edge.cityB())) {
                throw new IllegalArgumentException("Edge has an unknown city: " + edge);
            }
            if (edge.cityA().equals(edge.cityB())) {
                throw new IllegalArgumentException("Self connection: " + edge.cityA());
            }
            if (edge.cost() < 0) {
                throw new IllegalArgumentException("Negative connection cost: " + edge.cost());
            }
        }
    }

    /**
     * Resolves area numbers to the cities they contain.
     *
     * @param selectedAreas
     *            1-based area numbers
     *
     * @return union of the selected city sets
     */
    private Set<String> selectedCities(final Set<Integer> selectedAreas) {
        Objects.requireNonNull(selectedAreas, "areas");
        final Set<String> cities = new HashSet<>();
        for (final Integer area : selectedAreas) {
            if (area == null || area < 1 || area > areas.size()) {
                throw new IllegalArgumentException("Area must be 1 to " + areas.size() + ", got " + area + ".");
            }
            cities.addAll(areas.get(area));
        }
        return cities;
    }

    /**
     * Keeps master edges whose endpoints are both in the given city set.
     *
     * @param cities
     *            cities present in the zone
     *
     * @return restricted edge list
     */
    private List<ConnectionsImpl.Edge> edgesWithin(final Set<String> cities) {
        return edges.stream().filter(edge -> cities.contains(edge.cityA()) && cities.contains(edge.cityB())).toList();
    }

    /**
     * Shorthand for a master edge in the hardcoded map definitions.
     *
     * @param a
     *            first city id
     * @param b
     *            second city id
     * @param cost
     *            non-negative building cost
     *
     * @return one undirected edge
     */
    private static ConnectionsImpl.Edge edge(final String a, final String b, final int cost) {
        return new ConnectionsImpl.Edge(a, b, cost);
    }
}
