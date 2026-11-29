package sk.uniba.fmph.dcs.power_grid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * The game map as an immutable undirected weighted graph: vertices are cities (each belongs to one region), edges are
 * connections with a cost (0 is allowed).
 * <p>
 * Regions are numbered 1..N in the order of {@link #regions()}; this number is the "area" used to choose the playing
 * zone.
 * <ul>
 * <li>Germany: 1 northwest, 2 northeast, 3 west, 4 east, 5 southwest, 6 southeast</li>
 * <li>USA: 1 northwest, 2 west, 3 southwest, 4 central, 5 south, 6 east, 7 northeast</li>
 * </ul>
 * <p>
 * Typical use:
 *
 * <pre>{@code
 * MapGraph zone = MapGraph.germany().restrictedToAreas(Set.of(1, 3, 5));
 * int cost = zone.calculateConnectingCost(List.of("essen"), List.of("koeln", "aachen"));
 * }</pre>
 */
public final class MapGraph {

    /**
     * A city (vertex).
     *
     * @param id
     *            stable identifier used in connections
     * @param name
     *            human-readable name
     * @param region
     *            region name this city belongs to
     */
    public record City(String id, String name, String region) {
    }

    private final List<String> regions;
    private final Map<String, City> cities;
    private final Map<String, Map<String, Integer>> adjacency;

    private MapGraph(final List<String> regions, final Map<String, City> cities,
            final Map<String, Map<String, Integer>> adjacency) {
        this.regions = List.copyOf(regions);
        this.cities = Collections.unmodifiableMap(cities);
        this.adjacency = adjacency;
    }

    /**
     * Regions in area-number order (area n is {@code regions().get(n - 1)}).
     *
     * @return unmodifiable list of region names
     */
    public List<String> regions() {
        return regions;
    }

    /**
     * All city ids, in definition order.
     *
     * @return unmodifiable set of city ids
     */
    public Set<String> cities() {
        return cities.keySet();
    }

    public boolean hasCity(final String id) {
        return cities.containsKey(id);
    }

    public City city(final String id) {
        return requireCity(id);
    }

    public String regionOf(final String id) {
        return requireCity(id).region();
    }

    /**
     * Ids of the cities in the given region.
     *
     * @param region
     *            the region name
     *
     * @return ids of the cities in that region, in definition order
     */
    public Set<String> citiesInRegion(final String region) {
        final Set<String> result = new LinkedHashSet<>();
        for (final City city : cities.values()) {
            if (city.region().equals(region)) {
                result.add(city.id());
            }
        }
        return result;
    }

    /**
     * Cities directly connected to the given one.
     *
     * @param id
     *            id of the city
     *
     * @return ids of its direct neighbours
     */
    public Set<String> neighbours(final String id) {
        requireCity(id);
        return Collections.unmodifiableSet(adjacency.get(id).keySet());
    }

    /**
     * Cost of the direct connection of two cities, or empty if they are not directly connected.
     *
     * @param a
     *            id of the first city
     * @param b
     *            id of the second city
     *
     * @return the connection cost, or an empty optional if there is no direct connection
     */
    public OptionalInt directCost(final String a, final String b) {
        requireCity(a);
        requireCity(b);
        final Integer cost = adjacency.get(a).get(b);
        return cost == null ? OptionalInt.empty() : OptionalInt.of(cost);
    }

    public int numberOfCities() {
        return cities.size();
    }

    public int numberOfConnections() {
        int sum = 0;
        for (final Map<String, Integer> edges : adjacency.values()) {
            sum += edges.size();
        }
        return sum / 2;
    }

    /**
     * Whether every city can be reached from every other one.
     *
     * @return {@code true} when the graph has a single connected component
     */
    public boolean isConnected() {
        if (cities.isEmpty()) {
            return true;
        }
        final String start = cities.keySet().iterator().next();
        final Set<String> seen = new HashSet<>(Set.of(start));
        final ArrayDeque<String> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            for (final String next : adjacency.get(queue.poll()).keySet()) {
                if (seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return seen.size() == cities.size();
    }

    // playing zone

    /**
     * The sub-graph made of the given areas (1-based region numbers): only their cities and the connections between
     * them. Its {@link #regions()} are just the chosen regions.
     *
     * @param areas
     *            the 1-based region numbers to keep
     *
     * @return the sub-graph restricted to those areas
     */
    public MapGraph restrictedToAreas(final Set<Integer> areas) {
        Objects.requireNonNull(areas, "areas");
        final Set<String> chosen = new HashSet<>();
        for (final int area : areas) {
            if (area < 1 || area > regions.size()) {
                throw new IllegalArgumentException("Area must be 1 to " + regions.size() + ", got " + area);
            }
            chosen.add(regions.get(area - 1));
        }
        final List<String> chosenRegions = new ArrayList<>();
        for (final String region : regions) {
            if (chosen.contains(region)) {
                chosenRegions.add(region);
            }
        }
        final Map<String, City> keptCities = new LinkedHashMap<>();
        for (final City city : cities.values()) {
            if (chosen.contains(city.region())) {
                keptCities.put(city.id(), city);
            }
        }
        final Map<String, Map<String, Integer>> keptEdges = new HashMap<>();
        for (final String id : keptCities.keySet()) {
            final Map<String, Integer> edges = new LinkedHashMap<>();
            adjacency.get(id).forEach((other, cost) -> {
                if (keptCities.containsKey(other)) {
                    edges.put(other, cost);
                }
            });
            keptEdges.put(id, edges);
        }
        return new MapGraph(chosenRegions, keptCities, keptEdges);
    }

    /**
     * Whether the given areas form one connected playing zone (no area is cut off from the rest).
     *
     * @param areas
     *            the 1-based region numbers to check
     *
     * @return {@code true} when the selected areas form a connected zone
     */
    public boolean areasAreConnected(final Set<Integer> areas) {
        return restrictedToAreas(areas).isConnected();
    }

    // connection costs

    /**
     * Cheapest cost of joining {@code target} to the network {@code owned}: the cheapest path from any owned city to
     * the target, going through any cities. 0 if the network is empty (the first city costs nothing) or already
     * contains the target. Empty if the target cannot be reached.
     *
     * @param owned
     *            ids of the cities already in the network
     * @param target
     *            id of the city to connect
     *
     * @return the cheapest connection cost, or an empty optional if the target cannot be reached
     */
    public OptionalInt cheapestConnectionCost(final Collection<String> owned, final String target) {
        requireCity(target);
        for (final String id : owned) {
            requireCity(id);
        }
        if (owned.isEmpty() || owned.contains(target)) {
            return OptionalInt.of(0);
        }
        final Map<String, Integer> best = new HashMap<>();
        final PriorityQueue<Map.Entry<String, Integer>> queue = new PriorityQueue<>(
                Map.Entry.comparingByValue(Comparator.naturalOrder()));
        for (final String id : owned) {
            best.put(id, 0);
            queue.add(Map.entry(id, 0));
        }
        while (!queue.isEmpty()) {
            final Map.Entry<String, Integer> current = queue.poll();
            if (current.getValue() > best.getOrDefault(current.getKey(), Integer.MAX_VALUE)) {
                continue;
            }
            if (current.getKey().equals(target)) {
                return OptionalInt.of(current.getValue());
            }
            for (final Map.Entry<String, Integer> edge : adjacency.get(current.getKey()).entrySet()) {
                final int cost = current.getValue() + edge.getValue();
                if (cost < best.getOrDefault(edge.getKey(), Integer.MAX_VALUE)) {
                    best.put(edge.getKey(), cost);
                    queue.add(Map.entry(edge.getKey(), cost));
                }
            }
        }
        return OptionalInt.empty();
    }

    /**
     * Total connection cost of buying the cities {@code to} (in this order) by a player who already owns the cities
     * {@code from}. Each new city is joined to the network as it was just before (owned cities plus the cities bought
     * earlier in the list), so the order matters.
     *
     * @param from
     *            ids of the cities already owned
     * @param to
     *            ids of the cities to buy, in purchase order
     *
     * @return the total connection cost of buying the cities in that order
     *
     * @throws IllegalArgumentException
     *             for an unknown city or one that cannot be reached in this graph
     */
    public int calculateConnectingCost(final List<String> from, final List<String> to) {
        final Set<String> network = new LinkedHashSet<>(from);
        int total = 0;
        for (final String target : to) {
            if (network.contains(target)) {
                throw new IllegalArgumentException("City already owned or listed twice: " + target);
            }
            total += cheapestConnectionCost(network, target)
                    .orElseThrow(() -> new IllegalArgumentException("City cannot be reached: " + target));
            network.add(target);
        }
        return total;
    }

    private City requireCity(final String id) {
        final City city = cities.get(id);
        if (city == null) {
            throw new IllegalArgumentException("Unknown city: " + id);
        }
        return city;
    }

    // maps
    public static MapGraph germany() {
        return new Builder("northwest", "northeast", "west", "east", "southwest", "southeast")
                .city("flensburg", "Flensburg", "northwest").city("kiel", "Kiel", "northwest")
                .city("hamburg", "Hamburg", "northwest").city("bremen", "Bremen", "northwest")
                .city("hannover", "Hannover", "northwest").city("dortmund", "Dortmund", "west")
                .city("duisburg", "Duisburg", "west").city("essen", "Essen", "west")
                .city("duesseldorf", "D\u00fcsseldorf", "west").city("koeln", "K\u00f6ln", "southwest")
                .city("aachen", "Aachen", "southwest").city("muenster", "M\u00fcnster", "west")
                .city("osnabrueck", "Osnabr\u00fcck", "west").city("kassel", "Kassel", "west")
                .city("frankfurt", "Frankfurt", "southwest").city("wiesbaden", "Wiesbaden", "southwest")
                .city("trier", "Trier", "southwest").city("saarbruecken", "Saarbr\u00fccken", "southwest")
                .city("mannheim", "Mannheim", "southwest").city("stuttgart", "Stuttgart", "southeast")
                .city("freiburg", "Freiburg", "southeast").city("konstanz", "Konstanz", "southeast")
                .city("augsburg", "Augsburg", "southeast").city("muenchen", "M\u00fcnchen", "southeast")
                .city("regensburg", "Regensburg", "southeast").city("nuernberg", "N\u00fcrnberg", "east")
                .city("wuerzburg", "W\u00fcrzburg", "east").city("erfurt", "Erfurt", "east")
                .city("halle", "Halle", "east").city("leipzig", "Leipzig", "east").city("dresden", "Dresden", "east")
                .city("magdeburg", "Magdeburg", "northeast").city("berlin", "Berlin", "northeast")
                .city("schwerin", "Schwerin", "northeast").city("rostock", "Rostock", "northeast")
                .city("wilhelmshaven", "Wilhelmshaven", "northwest").city("cuxhaven", "Cuxhaven", "northwest")
                .city("luebeck", "L\u00fcbeck", "northeast").city("torgelow", "Torgelow", "northeast")
                .city("frankfurt_oder", "Frankfurt (Oder)", "northeast").city("fulda", "Fulda", "east")
                .city("passau", "Passau", "southeast").connect("flensburg", "kiel", 4).connect("kiel", "hamburg", 8)
                .connect("hamburg", "schwerin", 8).connect("hamburg", "bremen", 11).connect("hamburg", "hannover", 17)
                .connect("schwerin", "rostock", 6).connect("schwerin", "magdeburg", 16)
                .connect("schwerin", "berlin", 18).connect("bremen", "hannover", 10).connect("bremen", "osnabrueck", 11)
                .connect("hannover", "magdeburg", 15).connect("hannover", "kassel", 15)
                .connect("osnabrueck", "muenster", 7).connect("muenster", "dortmund", 2).connect("dortmund", "essen", 4)
                .connect("duisburg", "essen", 0).connect("essen", "duesseldorf", 2).connect("duesseldorf", "koeln", 4)
                .connect("duesseldorf", "aachen", 9).connect("koeln", "aachen", 7).connect("koeln", "trier", 20)
                .connect("aachen", "trier", 19).connect("trier", "saarbruecken", 11).connect("trier", "wiesbaden", 18)
                .connect("saarbruecken", "mannheim", 11).connect("saarbruecken", "stuttgart", 17)
                .connect("frankfurt", "wiesbaden", 0).connect("frankfurt", "kassel", 13)
                .connect("frankfurt", "wuerzburg", 13).connect("wiesbaden", "mannheim", 11)
                .connect("mannheim", "stuttgart", 6).connect("stuttgart", "freiburg", 16)
                .connect("stuttgart", "augsburg", 15).connect("freiburg", "konstanz", 14)
                .connect("konstanz", "augsburg", 17).connect("augsburg", "muenchen", 6)
                .connect("augsburg", "nuernberg", 18).connect("muenchen", "regensburg", 10)
                .connect("regensburg", "nuernberg", 12).connect("nuernberg", "wuerzburg", 8)
                .connect("kassel", "erfurt", 15).connect("erfurt", "halle", 6).connect("halle", "magdeburg", 11)
                .connect("halle", "leipzig", 0).connect("leipzig", "dresden", 13).connect("magdeburg", "berlin", 10)
                .connect("wilhelmshaven", "bremen", 11).connect("cuxhaven", "hamburg", 11)
                .connect("luebeck", "hamburg", 6).connect("luebeck", "schwerin", 6).connect("luebeck", "kiel", 4)
                .connect("torgelow", "rostock", 19).connect("torgelow", "schwerin", 19)
                .connect("frankfurt_oder", "berlin", 6).connect("cuxhaven", "bremen", 8)
                .connect("wilhelmshaven", "osnabrueck", 14).connect("muenster", "essen", 6)
                .connect("dortmund", "koeln", 10).connect("osnabrueck", "hannover", 16)
                .connect("osnabrueck", "kassel", 20).connect("dortmund", "kassel", 18)
                .connect("dortmund", "frankfurt", 20).connect("koeln", "wiesbaden", 21)
                .connect("wiesbaden", "saarbruecken", 10).connect("stuttgart", "konstanz", 16)
                .connect("muenchen", "passau", 14).connect("passau", "regensburg", 12)
                .connect("regensburg", "augsburg", 13).connect("augsburg", "wuerzburg", 19)
                .connect("wuerzburg", "stuttgart", 12).connect("wuerzburg", "mannheim", 10)
                .connect("nuernberg", "erfurt", 21).connect("wuerzburg", "fulda", 11).connect("fulda", "frankfurt", 8)
                .connect("fulda", "kassel", 8).connect("fulda", "erfurt", 13).connect("erfurt", "hannover", 19)
                .connect("hannover", "schwerin", 19).connect("erfurt", "dresden", 19)
                .connect("dresden", "frankfurt_oder", 16).connect("frankfurt_oder", "leipzig", 21)
                .connect("halle", "berlin", 17).connect("berlin", "torgelow", 15).build();
    }

    public static MapGraph usa() {
        return new Builder("northwest", "west", "southwest", "central", "south", "east", "northeast")
                .city("seattle", "Seattle", "northwest").city("vancouver", "Vancouver", "northwest")
                .city("portland", "Portland", "west").city("regina", "Regina", "northwest")
                .city("calgary", "Calgary", "northwest").city("edmonton", "Edmonton", "northwest")
                .city("winnipeg", "Winnipeg", "northwest").city("minneapolis", "Minneapolis", "northwest")
                .city("sanfrancisco", "San Francisco", "west").city("losangeles", "Los Angeles", "west")
                .city("sandiego", "San Diego", "west").city("lasvegas", "Las Vegas", "west")
                .city("saltlakecity", "Salt Lake City", "west").city("juarez", "Juarez", "southwest")
                .city("chihuahua", "Chihuahua", "southwest").city("guadalajara", "Guadalajara", "southwest")
                .city("albuquerque", "Albuquerque", "southwest").city("mexicocityn", "Mexico City (N)", "southwest")
                .city("mexicocitys", "Mexico City (S)", "southwest").city("monterrey", "Monterrey", "southwest")
                .city("denver", "Denver", "west").city("milwaukee", "Milwaukee", "central")
                .city("memphis", "Memphis", "central").city("kansascity", "Kansas City", "central")
                .city("oklahomacity", "Oklahoma City", "central").city("stlouis", "St. Louis", "central")
                .city("houston", "Houston", "south").city("neworleans", "New Orleans", "south")
                .city("sanantonio", "San Antonio", "south").city("dallas", "Dallas", "south")
                .city("atlanta", "Atlanta", "south").city("jacksonville", "Jacksonville", "south")
                .city("miami", "Miami", "south").city("chicago", "Chicago", "central")
                .city("detroit", "Detroit", "east").city("toronto", "Toronto", "east")
                .city("pittsburgh", "Pittsburgh", "east").city("nashville", "Nashville", "east")
                .city("columbus", "Columbus", "east").city("indianapolis", "Indianapolis", "central")
                .city("philadelphia", "Philadelphia", "northeast").city("charlotte", "Charlotte", "east")
                .city("washington", "Washington", "east").city("newyorks", "New York (S)", "northeast")
                .city("newyorkn", "New York (N)", "northeast").city("montreal", "Montreal", "northeast")
                .city("boston", "Boston", "northeast").city("quebec", "Quebec", "northeast")
                .city("ottawa", "Ottawa", "northeast").connect("seattle", "vancouver", 4)
                .connect("seattle", "portland", 5).connect("vancouver", "regina", 28)
                .connect("vancouver", "calgary", 16).connect("regina", "calgary", 14).connect("calgary", "edmonton", 5)
                .connect("winnipeg", "minneapolis", 13).connect("portland", "sanfrancisco", 20)
                .connect("regina", "saltlakecity", 29).connect("sanfrancisco", "losangeles", 12)
                .connect("losangeles", "sandiego", 3).connect("losangeles", "lasvegas", 8)
                .connect("lasvegas", "saltlakecity", 14).connect("saltlakecity", "denver", 14)
                .connect("juarez", "chihuahua", 8).connect("juarez", "albuquerque", 9)
                .connect("chihuahua", "guadalajara", 23).connect("guadalajara", "mexicocitys", 10)
                .connect("mexicocityn", "monterrey", 17).connect("houston", "neworleans", 12)
                .connect("denver", "albuquerque", 12).connect("denver", "kansascity", 19)
                .connect("memphis", "kansascity", 14).connect("kansascity", "stlouis", 8)
                .connect("kansascity", "oklahomacity", 10).connect("stlouis", "chicago", 9)
                .connect("stlouis", "indianapolis", 9).connect("sanantonio", "dallas", 9)
                .connect("atlanta", "jacksonville", 10).connect("jacksonville", "miami", 12)
                .connect("chicago", "detroit", 7).connect("chicago", "indianapolis", 6).connect("detroit", "toronto", 8)
                .connect("detroit", "columbus", 7).connect("toronto", "pittsburgh", 11)
                .connect("pittsburgh", "columbus", 6).connect("pittsburgh", "philadelphia", 9)
                .connect("columbus", "nashville", 15).connect("columbus", "indianapolis", 7)
                .connect("nashville", "indianapolis", 9).connect("philadelphia", "washington", 5)
                .connect("charlotte", "washington", 4).connect("philadelphia", "newyorks", 3)
                .connect("newyorks", "newyorkn", 0).connect("newyorkn", "montreal", 12).connect("montreal", "boston", 9)
                .connect("edmonton", "regina", 15).connect("portland", "saltlakecity", 22)
                .connect("saltlakecity", "sanfrancisco", 22).connect("sanfrancisco", "lasvegas", 16)
                .connect("lasvegas", "denver", 25).connect("sandiego", "juarez", 22)
                .connect("losangeles", "albuquerque", 25).connect("denver", "winnipeg", 26)
                .connect("oklahomacity", "denver", 17).connect("regina", "denver", 24)
                .connect("mexicocityn", "mexicocitys", 0).connect("monterrey", "guadalajara", 16)
                .connect("monterrey", "sanantonio", 10).connect("monterrey", "chihuahua", 14)
                .connect("albuquerque", "lasvegas", 18).connect("denver", "minneapolis", 23)
                .connect("minneapolis", "milwaukee", 10).connect("minneapolis", "kansascity", 14)
                .connect("oklahomacity", "albuquerque", 18).connect("chihuahua", "sanantonio", 16)
                .connect("toronto", "ottawa", 8).connect("juarez", "dallas", 19).connect("dallas", "oklahomacity", 7)
                .connect("dallas", "houston", 8).connect("sanantonio", "houston", 6).connect("juarez", "sanantonio", 18)
                .connect("jacksonville", "neworleans", 20).connect("neworleans", "dallas", 16)
                .connect("dallas", "memphis", 15).connect("memphis", "oklahomacity", 15)
                .connect("chicago", "milwaukee", 3).connect("chicago", "kansascity", 16)
                .connect("nashville", "stlouis", 9).connect("memphis", "nashville", 7)
                .connect("memphis", "neworleans", 14).connect("atlanta", "neworleans", 16)
                .connect("jacksonville", "charlotte", 12).connect("atlanta", "charlotte", 8)
                .connect("atlanta", "nashville", 8).connect("atlanta", "memphis", 12).connect("memphis", "stlouis", 9)
                .connect("pittsburgh", "newyorkn", 11).connect("boston", "newyorks", 7).connect("quebec", "montreal", 5)
                .connect("montreal", "ottawa", 3).connect("nashville", "washington", 22)
                .connect("newyorkn", "toronto", 14).connect("ottawa", "newyorkn", 13)
                .connect("charlotte", "nashville", 12).connect("washington", "pittsburgh", 7)
                .connect("washington", "columbus", 12).connect("columbus", "chicago", 10)
                .connect("regina", "winnipeg", 11).build();
    }

    // builder

    /** Builds a graph from city and connection definitions. */
    public static final class Builder {

        private final List<String> regions;
        private final Map<String, City> cities = new LinkedHashMap<>();
        private final Map<String, Map<String, Integer>> adjacency = new HashMap<>();

        public Builder(final String... regions) {
            this.regions = List.of(regions);
        }

        public Builder city(final String id, final String name, final String region) {
            if (!regions.contains(region)) {
                throw new IllegalArgumentException("Unknown region: " + region);
            }
            if (cities.putIfAbsent(id, new City(id, name, region)) != null) {
                throw new IllegalArgumentException("Duplicate city: " + id);
            }
            adjacency.put(id, new LinkedHashMap<>());
            return this;
        }

        /**
         * Adds an undirected connection; repeating the same connection with the same cost is ignored.
         *
         * @param a
         *            id of the first city
         * @param b
         *            id of the second city
         * @param cost
         *            non-negative cost of the connection
         *
         * @return this builder
         */
        public Builder connect(final String a, final String b, final int cost) {
            if (!cities.containsKey(a) || !cities.containsKey(b) || a.equals(b)) {
                throw new IllegalArgumentException("Bad connection: " + a + " - " + b);
            }
            if (cost < 0) {
                throw new IllegalArgumentException("Negative cost: " + a + " - " + b);
            }
            final Integer existing = adjacency.get(a).get(b);
            if (existing != null && existing != cost) {
                throw new IllegalArgumentException("Conflicting costs for " + a + " - " + b);
            }
            adjacency.get(a).put(b, cost);
            adjacency.get(b).put(a, cost);
            return this;
        }

        public MapGraph build() {
            final Map<String, Map<String, Integer>> copy = new HashMap<>();
            adjacency.forEach((id, edges) -> copy.put(id, Collections.unmodifiableMap(new LinkedHashMap<>(edges))));
            return new MapGraph(regions, new LinkedHashMap<>(cities), copy);
        }
    }
}
