package sk.uniba.fmph.dcs.power_grid;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Towns component: owns the houses standing on the map.
 * <p>
 * Setup supplies connection costs, so this class does not care how the graph was built. A house costs 10 Elektro;
 * connecting a newly used city costs extra, with the first city of a player's network free. Step 3 permits a second
 * house in one city, earlier steps do not.
 * </p>
 */
public final class TownsImpl implements Towns {

    /** Price of one house, excluding connection costs. */
    public static final int HOUSE_PRICE = 10;

    private static final int HOUSE_SUPPLY = 24;

    private final Connections connections;
    private final Set<String> cities;
    private final Map<PlayerColor, Map<String, Integer>> houses = new EnumMap<>(PlayerColor.class);
    private int housesPerCity = 1;

    public TownsImpl(final Connections connections, final Collection<String> cities) {
        this.connections = Objects.requireNonNull(connections, "connections");
        this.cities = Set.copyOf(Objects.requireNonNull(cities, "cities"));
    }

    @Override
    public Variant<Integer, RequestError> buyHouses(final PlayerColor player, final List<String> townNames,
            final int maxMoney) {
        if (player == null || townNames == null || townNames.stream().anyMatch(Objects::isNull)) {
            return error("invalid house order");
        }
        if (new HashSet<>(townNames).size() != townNames.size()) {
            return error("a city may receive only one house per turn");
        }
        if (getNumberOfHouses(player) + townNames.size() > HOUSE_SUPPLY) {
            return error("the player has no houses left");
        }

        final Map<String, Integer> owned = houses.computeIfAbsent(player, key -> new HashMap<>());
        for (final String town : townNames) {
            if (!cities.contains(town)) {
                return error("unknown city " + town);
            }
            if (owned.getOrDefault(town, 0) >= housesPerCity) {
                return error("city " + town + " is full");
            }
        }

        final int connectionCost;
        try {
            connectionCost = connectionCost(owned, townNames);
        } catch (IllegalArgumentException exception) {
            return error(exception.getMessage());
        }

        final int total = townNames.size() * HOUSE_PRICE + connectionCost;
        if (total > maxMoney) {
            return error("houses cost " + total + ", player has " + maxMoney);
        }

        // Commit only after every check and the price quote have succeeded.
        for (final String town : townNames) {
            owned.merge(town, 1, Integer::sum);
        }
        return Variant.success(total);
    }

    private int connectionCost(final Map<String, Integer> owned, final List<String> townNames) {
        final List<String> newCities = townNames.stream().filter(town -> !owned.containsKey(town)).toList();
        if (newCities.isEmpty()) {
            return 0;
        }

        final List<String> network = new ArrayList<>(owned.keySet());
        if (network.isEmpty()) {
            // The first house starts a network for free; the rest are connected in the given order.
            return connections.calculateConnectingCost(List.of(newCities.get(0)),
                    newCities.subList(1, newCities.size()));
        }
        return connections.calculateConnectingCost(network, newCities);
    }

    @Override
    public int getNumberOfHouses(final PlayerColor player) {
        return houses.getOrDefault(player, Map.of()).values().stream().mapToInt(Integer::intValue).sum();
    }

    @Override
    public int getMaxNumberOfHouses() {
        return HOUSE_SUPPLY;
    }

    @Override
    public void startStep2() {
        // House capacity per city changes only in step 3.
    }

    @Override
    public void startStep3() {
        housesPerCity = 2;
    }

    private static Variant<Integer, RequestError> error(final String description) {
        return Variant.failure(new RequestError("Cannot build houses: " + description));
    }
}
