package sk.uniba.fmph.dcs.power_grid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import sk.uniba.fmph.dcs.power_grid.phases.AuctionPowerPlants;
import sk.uniba.fmph.dcs.power_grid.phases.BuildingHousesImpl;
import sk.uniba.fmph.dcs.power_grid.phases.BuyingResourcesImpl;
import sk.uniba.fmph.dcs.power_grid.phases.BureaucracyImpl;
import sk.uniba.fmph.dcs.power_grid.phases.DeterminePlayerOrder;
import sk.uniba.fmph.dcs.power_grid.phases.DeterminePlayerOrderImpl;
import sk.uniba.fmph.dcs.power_grid.phases.PlaceholderAuctionPowerPlants;

/**
 * Standard wiring for a Power Grid game.
 * <p>
 * This is the only place that knows concrete implementations. It validates the requested map and playing zone,
 * translates the zone into {@link Connections}, builds one board per player and returns the ready object graph. The
 * controller then only advances phases.
 * </p>
 */
public final class DefaultGameSetup implements GameSetup {

    private static final int START_MONEY = 50;

    @Override
    public Result create(final Config config) {
        Objects.requireNonNull(config, "config");
        final int players = config.numberOfPlayers();
        if (players < 3 || players > 6) {
            throw new IllegalArgumentException("Supported number of players is 3 to 6.");
        }

        final MapGraph map = Objects.requireNonNull(config.map(), "map");
        final Set<Integer> areas = Objects.requireNonNull(config.areas(), "areas");
        if (areas.size() != areaCount(players)) {
            throw new IllegalArgumentException(
                    players + " players play on exactly " + areaCount(players) + " areas, got " + areas.size() + ".");
        }
        if (!map.areasAreConnected(areas)) {
            throw new IllegalArgumentException("The selected areas do not form a connected playing zone.");
        }

        final List<PlayerColor> colors = List.copyOf(Arrays.asList(PlayerColor.values()).subList(0, players));

        // Shared state: phases and boards all look at the same market and pool.
        final ResourcePool pool = new ResourcePoolImpl(initialSupply(), "usa".equalsIgnoreCase(map.name()));
        final ResourceMarket resourceMarket = new ResourceMarket(pool, startingMarketTokens(),
                refillingPattern(players));
        final PowerPlantMarket plantMarket = new PlaceholderPowerPlantMarket();

        // Map data ends here; from now on only connection costs are needed.
        final List<ConnectionsImpl.Edge> zoneEdges = map.edgesForAreas(areas);
        final Connections connections = new ConnectionsImpl(zoneEdges);
        final Set<String> cities = new HashSet<>();
        for (final ConnectionsImpl.Edge edge : zoneEdges) {
            cities.add(edge.cityA());
            cities.add(edge.cityB());
        }
        final Towns towns = new PlaceholderTowns(connections, cities);

        final Map<PlayerColor, PlayerBoardFacade> boards = new EnumMap<>(PlayerColor.class);
        for (final PlayerColor color : colors) {
            boards.put(color, PlayerBoardFacadeImpl.create(resourceMarket, pool, towns, START_MONEY));
        }

        final CheckAndBumpStep step = new CheckAndBumpStepImpl(towns, resourceMarket, plantMarket, players);
        final DeterminePlayerOrder order = new DeterminePlayerOrderImpl(colors, boards, towns, config.random());
        final AuctionPowerPlants auction = new PlaceholderAuctionPowerPlants();

        return new GameSetup.Result(order.reorder(), map.name(), Set.copyOf(areas), order, auction,
                new BuyingResourcesImpl(boards), new BuildingHousesImpl(boards, towns),
                new BureaucracyImpl(boards, resourceMarket, plantMarket, step), step, plantMarket, resourceMarket,
                towns, Collections.unmodifiableMap(boards));
    }

    private static int areaCount(final int players) {
        return switch (players) {
            case 3 -> 3;
            case 4 -> 4;
            case 5, 6 -> 5;
            default -> throw new IllegalArgumentException("Unsupported number of players: " + players);
        };
    }

    private static List<Resource> startingMarketTokens() {
        final List<Resource> tokens = new ArrayList<>();
        tokens.addAll(Collections.nCopies(24, Resource.COAL));
        tokens.addAll(Collections.nCopies(18, Resource.OIL));
        tokens.addAll(Collections.nCopies(9, Resource.GARBAGE));
        tokens.addAll(Collections.nCopies(2, Resource.URANIUM));
        return tokens;
    }

    /**
     * Returns the resource tokens that remain in the common supply after the initial market placement.
     *
     * @return supply counts by resource type
     */
    private static Map<Resource, Integer> initialSupply() {
        // The market starts with 24 coal, 18 oil, 9 garbage and 2 uranium; the physical totals are 24/24/24/12.
        return Map.of(Resource.COAL, 0, Resource.OIL, 6, Resource.GARBAGE, 15, Resource.URANIUM, 10);
    }

    private static Map<Integer, Map<Resource, Integer>> refillingPattern(final int players) {
        final List<List<Integer>> rows = switch (players) {
            case 3 -> List.of(List.of(4, 2, 1, 1), List.of(5, 3, 2, 1), List.of(3, 4, 3, 1));
            case 4 -> List.of(List.of(5, 3, 2, 1), List.of(6, 4, 3, 2), List.of(4, 5, 4, 2));
            case 5 -> List.of(List.of(5, 4, 3, 2), List.of(7, 5, 3, 3), List.of(5, 6, 5, 2));
            case 6 -> List.of(List.of(7, 5, 3, 2), List.of(9, 6, 5, 3), List.of(6, 7, 6, 3));
            default -> throw new IllegalArgumentException("Unsupported number of players: " + players);
        };

        final Map<Integer, Map<Resource, Integer>> pattern = new LinkedHashMap<>();
        for (int step = 1; step <= 3; step++) {
            final Map<Resource, Integer> amounts = new EnumMap<>(Resource.class);
            amounts.put(Resource.COAL, rows.get(step - 1).get(0));
            amounts.put(Resource.OIL, rows.get(step - 1).get(1));
            amounts.put(Resource.GARBAGE, rows.get(step - 1).get(2));
            amounts.put(Resource.URANIUM, rows.get(step - 1).get(3));
            pattern.put(step, amounts);
        }
        return pattern;
    }
}
