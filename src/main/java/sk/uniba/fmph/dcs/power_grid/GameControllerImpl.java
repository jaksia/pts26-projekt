package sk.uniba.fmph.dcs.power_grid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

import sk.uniba.fmph.dcs.power_grid.phases.AuctionPowerPlants;
import sk.uniba.fmph.dcs.power_grid.phases.BuildingHouses;
import sk.uniba.fmph.dcs.power_grid.phases.BuildingHousesImpl;
import sk.uniba.fmph.dcs.power_grid.phases.BuyingResources;
import sk.uniba.fmph.dcs.power_grid.phases.BuyingResourcesImpl;
import sk.uniba.fmph.dcs.power_grid.phases.Bureaucracy;
import sk.uniba.fmph.dcs.power_grid.phases.BureaucracyImpl;
import sk.uniba.fmph.dcs.power_grid.phases.DeterminePlayerOrder;
import sk.uniba.fmph.dcs.power_grid.phases.DeterminePlayerOrderImpl;
import sk.uniba.fmph.dcs.power_grid.phases.PhaseStatus;
import sk.uniba.fmph.dcs.power_grid.phases.PlaceholderAuctionPowerPlants;

/**
 * Coordinates the phases of a Power Grid game.
 * <p>
 * Round structure (see rules):
 * </p>
 * <ol>
 * <li>Determine Player Order (handled by {@link DeterminePlayerOrder}, no player actions)</li>
 * <li>Auction Power Plants (player order)</li>
 * <li>Buy Resources (reverse player order)</li>
 * <li>Build Houses (reverse player order)</li>
 * <li>Bureaucracy (player order)</li>
 * </ol>
 * <p>
 * The controller owns the current {@link GamePhase}, forwards player actions to the active phase and switches phases
 * when a phase reports {@link PhaseStatus#PHASE_ENDS}. After every successful atomic bidding action it checks the
 * acting player's {@link PlayerBoardFacade#isAbovePowerPlantLimit()} flag. If that flag is set, only
 * {@link #removePowerPlant(PlayerColor, PowerPlantNumber, List)} from that player is accepted until the flag clears; a
 * phase transition reported by the bidding action is deferred meanwhile.
 * </p>
 * <p>
 * Collaborators that are not implemented yet are supplied by top-level placeholder classes. They carry no game state
 * beyond the injected collaborators and only allow the controller to be constructed and driven through its phases.
 * </p>
 */
public final class GameControllerImpl implements GameController {

    private final DeterminePlayerOrder determinePlayerOrder;
    private final AuctionPowerPlants auctionPowerPlants;
    private final BuyingResources buyingResources;
    private final BuildingHouses buildingHouses;
    private final Bureaucracy bureaucracy;
    private final CheckAndBumpStep checkAndBumpStep;
    private final PowerPlantMarket powerPlantMarket;
    private final ResourceMarket resourceMarket;
    private final List<PlayerBoardFacade> playerBoards;
    private final Map<PlayerColor, PlayerBoardFacade> boardsByColor;
    private final GameMap map;
    private final Set<Integer> areas;

    private GamePhase gamePhase;
    private List<PlayerColor> playerOrder;
    private PlayerColor pendingRemovalPlayer;
    private Variant<PhaseStatus, RequestError> pendingAuctionResult;

    /**
     * Starts a new game on one of the two official maps.
     *
     * @param numberOfPlayers
     *            3 to 6 players; they receive the first N colors of {@link PlayerColor}
     * @param map
     *            the map to play on
     * @param areas
     *            the numbers of the connected areas forming the playing zone (3 players: 3 areas, 4 players: 4 areas, 5
     *            and 6 players: 5 areas)
     */
    public GameControllerImpl(final int numberOfPlayers, final GameMap map, final Set<Integer> areas) {
        this(numberOfPlayers, map, areas, new Random());
    }

    /**
     * Starts a new game with a supplied source of randomness, which makes the initial player order reproducible in
     * tests.
     *
     * @param numberOfPlayers
     *            3 to 6 players
     * @param map
     *            the map to play on
     * @param areas
     *            the connected areas forming the playing zone
     * @param random
     *            source of randomness for the initial player order
     */
    public GameControllerImpl(final int numberOfPlayers, final GameMap map, final Set<Integer> areas,
            final Random random) {
        this(GameSetup.build(numberOfPlayers, map, areas, Objects.requireNonNull(random, "random")));
    }

    /**
     * Creates a controller from already constructed collaborators. Useful for isolated controller tests.
     *
     * @param determinePlayerOrder
     *            player order and final scoring
     * @param auctionPowerPlants
     *            auction phase
     * @param buyingResources
     *            resource buying phase
     * @param buildingHouses
     *            house building phase
     * @param bureaucracy
     *            bureaucracy phase
     * @param checkAndBumpStep
     *            step tracker
     * @param powerPlantMarket
     *            power plant market
     * @param resourceMarket
     *            resource market
     * @param playerBoards
     *            one board per player, in {@link PlayerColor} order
     */
    public GameControllerImpl(final DeterminePlayerOrder determinePlayerOrder,
            final AuctionPowerPlants auctionPowerPlants, final BuyingResources buyingResources,
            final BuildingHouses buildingHouses, final Bureaucracy bureaucracy, final CheckAndBumpStep checkAndBumpStep,
            final PowerPlantMarket powerPlantMarket, final ResourceMarket resourceMarket,
            final List<PlayerBoardFacade> playerBoards) {
        this(new GameSetup.Components(determinePlayerOrder, auctionPowerPlants, buyingResources, buildingHouses,
                bureaucracy, checkAndBumpStep, powerPlantMarket, resourceMarket, playerBoards, null, Set.of()));
    }

    private GameControllerImpl(final GameSetup.Components parts) {
        this.determinePlayerOrder = Objects.requireNonNull(parts.determinePlayerOrder());
        this.auctionPowerPlants = Objects.requireNonNull(parts.auctionPowerPlants());
        this.buyingResources = Objects.requireNonNull(parts.buyingResources());
        this.buildingHouses = Objects.requireNonNull(parts.buildingHouses());
        this.bureaucracy = Objects.requireNonNull(parts.bureaucracy());
        this.checkAndBumpStep = Objects.requireNonNull(parts.checkAndBumpStep());
        this.powerPlantMarket = Objects.requireNonNull(parts.powerPlantMarket());
        this.resourceMarket = Objects.requireNonNull(parts.resourceMarket());
        this.playerBoards = List.copyOf(Objects.requireNonNull(parts.playerBoards()));
        if (playerBoards.size() < 2 || playerBoards.size() > PlayerColor.values().length) {
            throw new IllegalArgumentException("Power Grid is played by 2 to 6 players.");
        }
        this.boardsByColor = boardsByColor(playerBoards);
        this.map = parts.map();
        this.areas = parts.areas() == null ? Set.of() : Set.copyOf(parts.areas());

        // DeterminePlayerOrderImpl randomizes on its first call; later calls order by houses and plants.
        this.playerOrder = new ArrayList<>(determinePlayerOrder.reorder());
        startAuction();
    }

    // Phase 2

    @Override
    public synchronized Optional<RequestError> selectPowerPlantToBid(final PlayerColor player,
            final PowerPlantNumber ppn, final int firstBid) {
        return auctionAction(player, () -> auctionPowerPlants.selectPowerPlantToBid(player, ppn, firstBid));
    }

    @Override
    public synchronized Optional<RequestError> doNotWantPowerPlant(final PlayerColor player) {
        return auctionAction(player, () -> auctionPowerPlants.doNotWantPowerPlant(player));
    }

    @Override
    public synchronized Optional<RequestError> bidForCurrentPowerPlant(final PlayerColor player, final int bid) {
        return auctionAction(player, () -> auctionPowerPlants.bidForCurrentPowerPlant(playerId(player), bid));
    }

    @Override
    public synchronized Optional<RequestError> doNotBidForCurrentPowerPlant(final PlayerColor player) {
        return auctionAction(player, () -> auctionPowerPlants.doNotBidForCurrentPowerPlant(playerId(player)));
    }

    @Override
    public synchronized Optional<RequestError> removePowerPlant(final PlayerColor player, final PowerPlantNumber ppn,
            final List<Resource> resources) {
        final Optional<RequestError> rejection = checkAction(GamePhase.AUCTION_POWER_PLANTS, player);
        if (rejection.isPresent()) {
            return rejection;
        }
        if (pendingRemovalPlayer == null) {
            return error("No power plant removal is pending.");
        }
        if (!pendingRemovalPlayer.equals(player)) {
            return error("Player " + pendingRemovalPlayer + " must remove a power plant first.");
        }

        final Variant<PhaseStatus, RequestError> result = auctionPowerPlants.removePowerPlant(player, ppn, resources);
        if (result instanceof Variant.Failure<PhaseStatus, RequestError> failure) {
            return Optional.of(failure.error());
        }
        // The player may still hold too many plants; keep the gate until the flag is cleared.
        if (boardsByColor.get(player).isAbovePowerPlantLimit()) {
            return Optional.empty();
        }

        final Variant<PhaseStatus, RequestError> deferred = pendingAuctionResult;
        pendingRemovalPlayer = null;
        pendingAuctionResult = null;
        // Removing a plant never advances the auction; apply the result of the bidding action instead.
        return advance(deferred == null ? result : deferred);
    }

    // Phase 3

    @Override
    public synchronized Optional<RequestError> buyResources(final PlayerColor player, final List<Resource> resources) {
        return perform(GamePhase.BUY_RESOURCES, player, () -> buyingResources.buyResources(player, resources));
    }

    // Phase 4

    @Override
    public synchronized Optional<RequestError> buyHouses(final PlayerColor player, final List<String> townNames) {
        // An empty list of towns is allowed: the player just ends their turn.
        return perform(GamePhase.BUY_HOUSES, player, () -> buildingHouses.buyHouses(player, townNames));
    }

    // Phase 5

    @Override
    public synchronized Optional<RequestError> usePowerPlants(final PlayerColor player,
            final List<PowerPlantNumber> ppns, final List<Resource> resourcesToBurn) {
        return perform(GamePhase.BUREAUCRACY, player, () -> bureaucracy.usePowerPlants(player, ppns, resourcesToBurn));
    }

    // State

    @Override
    public synchronized String getState() {
        final JSONObject state = new JSONObject();
        state.put("gamePhase", gamePhase.name());
        state.put("step", checkAndBumpStep.getStep());

        final JSONArray order = new JSONArray();
        for (PlayerColor color : playerOrder) {
            order.put(color.name());
        }
        state.put("playerOrder", order);
        state.put("map", map == null ? "" : map.name());

        final JSONArray selectedAreas = new JSONArray();
        areas.stream().sorted().forEach(selectedAreas::put);
        state.put("areas", selectedAreas);

        if (gamePhase == GamePhase.GAME_END) {
            final JSONArray result = new JSONArray();
            for (PlayerColor color : determinePlayerOrder.gameResult()) {
                result.put(color.name());
            }
            state.put("gameResult", result);
        } else {
            state.put("phaseState", currentPhaseState());
        }

        state.put("resourceMarket", resourceMarket.toString());
        final JSONArray players = new JSONArray();
        for (PlayerBoardFacade board : playerBoards) {
            players.put(board.state());
        }
        state.put("players", players);
        return state.toString();
    }

    // Phase management

    /**
     * Handles an auction bidding action, including the over-limit removal gate.
     *
     * @param player
     *            the acting player
     * @param action
     *            the phase action to run
     *
     * @return an error if the action is rejected, empty otherwise
     */
    private Optional<RequestError> auctionAction(final PlayerColor player, final PhaseAction action) {
        final Optional<RequestError> rejection = checkAction(GamePhase.AUCTION_POWER_PLANTS, player);
        if (rejection.isPresent()) {
            return rejection;
        }
        if (pendingRemovalPlayer != null) {
            return error("Player " + pendingRemovalPlayer + " must remove a power plant first.");
        }

        final Variant<PhaseStatus, RequestError> result = action.run();
        if (result instanceof Variant.Failure<PhaseStatus, RequestError> failure) {
            return Optional.of(failure.error());
        }
        if (boardsByColor.get(player).isAbovePowerPlantLimit()) {
            // Remember the phase result; the transition is applied once the removal is resolved.
            pendingRemovalPlayer = player;
            pendingAuctionResult = result;
            return Optional.empty();
        }
        return advance(result);
    }

    /**
     * Common handling of every non-auction player action: checks the game is not over, that the action belongs to the
     * active phase, that the player takes part in this game, runs the action and advances the game.
     *
     * @param expected
     *            the phase the action belongs to
     * @param player
     *            the acting player
     * @param action
     *            the phase action to run
     *
     * @return an error if the action is rejected, empty otherwise
     */
    private Optional<RequestError> perform(final GamePhase expected, final PlayerColor player,
            final PhaseAction action) {
        final Optional<RequestError> rejection = checkAction(expected, player);
        if (rejection.isPresent()) {
            return rejection;
        }
        return advance(action.run());
    }

    /**
     * Validates a player action against the current phase and the set of players.
     *
     * @param expected
     *            the phase the action belongs to
     * @param player
     *            the acting player
     *
     * @return an error describing why the action is rejected, or empty if it may proceed
     */
    private Optional<RequestError> checkAction(final GamePhase expected, final PlayerColor player) {
        if (player == null) {
            return error("Player must be specified.");
        }
        if (gamePhase == GamePhase.GAME_END) {
            return error("The game has already ended.");
        }
        if (!boardsByColor.containsKey(player)) {
            return error("Player " + player + " is not part of this game.");
        }
        if (gamePhase != expected) {
            return error("Action not allowed now: current phase is " + gamePhase + ", but this action belongs to "
                    + expected + ".");
        }
        return Optional.empty();
    }

    /**
     * Interprets the result of a phase and advances the game accordingly.
     *
     * @param result
     *            the phase result to interpret
     *
     * @return the error carried by a failed result, or empty after a successful result
     */
    private Optional<RequestError> advance(final Variant<PhaseStatus, RequestError> result) {
        if (result instanceof Variant.Failure<PhaseStatus, RequestError> failure) {
            return Optional.of(failure.error());
        }
        if (!(result instanceof Variant.Success<PhaseStatus, RequestError> success)) {
            throw new IllegalStateException("Unexpected phase result: " + result);
        }

        switch (success.value()) {
            case PHASE_CONTINUES -> {
            }
            case PHASE_ENDS -> enterNextPhase();
            case GAME_ENDS -> gamePhase = GamePhase.GAME_END;
            default -> throw new IllegalStateException("Unknown phase status: " + success.value());
        }
        return Optional.empty();
    }

    private void enterNextPhase() {
        switch (gamePhase) {
            case AUCTION_POWER_PLANTS -> afterAuction();
            case BUY_RESOURCES -> startBuildingHouses();
            case BUY_HOUSES -> startBureaucracy();
            case BUREAUCRACY -> startNewRound();
            default -> throw new IllegalStateException("No phase follows " + gamePhase);
        }
    }

    private void startAuction() {
        gamePhase = GamePhase.AUCTION_POWER_PLANTS;
        auctionPowerPlants.startPhase(playerOrder);
    }

    private void afterAuction() {
        // A Step 3 card drawn in phase 2 takes effect immediately.
        if (powerPlantMarket.isStep3Start()) {
            checkAndBumpStep.checkAndBumpToStep3();
        }
        gamePhase = GamePhase.BUY_RESOURCES;
        // BuyingResourcesImpl reverses the order itself; pass the current order unchanged.
        buyingResources.startPhase(playerOrder);
    }

    private void startBuildingHouses() {
        gamePhase = GamePhase.BUY_HOUSES;
        // BuildingHousesImpl reverses the order itself; pass the current order unchanged.
        buildingHouses.startPhase(playerOrder);
    }

    private void startBureaucracy() {
        gamePhase = GamePhase.BUREAUCRACY;
        // BureaucracyImpl performs the Step 2 check at the start of the phase.
        bureaucracy.startPhase(playerOrder);
    }

    private void startNewRound() {
        // A Step 3 card drawn in phase 5 takes effect at the start of the next round.
        if (powerPlantMarket.isStep3Start()) {
            checkAndBumpStep.checkAndBumpToStep3();
        }
        playerOrder = new ArrayList<>(determinePlayerOrder.reorder());
        startAuction();
    }

    private String currentPhaseState() {
        return switch (gamePhase) {
            case AUCTION_POWER_PLANTS -> auctionPowerPlants.getState();
            case BUY_RESOURCES -> buyingResources.getState();
            case BUY_HOUSES -> buildingHouses.getState();
            case BUREAUCRACY -> bureaucracy.getState();
            case GAME_END -> "";
        };
    }

    // Helpers

    private static Map<PlayerColor, PlayerBoardFacade> boardsByColor(final List<PlayerBoardFacade> boards) {
        final PlayerColor[] colors = PlayerColor.values();
        final Map<PlayerColor, PlayerBoardFacade> result = new EnumMap<>(PlayerColor.class);
        for (int i = 0; i < boards.size(); i++) {
            result.put(colors[i], boards.get(i));
        }
        return Collections.unmodifiableMap(result);
    }

    /**
     * AuctionPowerPlants.bidForCurrentPowerPlant and doNotBidForCurrentPowerPlant take an int playerId, unlike the
     * other methods, which take PlayerColor.
     *
     * @param player
     *            the player to convert
     *
     * @return the int id expected by the auction phase
     */
    private static int playerId(final PlayerColor player) {
        return player.ordinal();
    }

    private static Optional<RequestError> error(final String description) {
        return Optional.of(new RequestError(description));
    }

    @FunctionalInterface
    private interface PhaseAction {
        Variant<PhaseStatus, RequestError> run();
    }

    // Nested classes

    /** The two official maps and the topology of their six areas. */
    public enum GameMap {
        GERMANY(adjacency()), USA(adjacency());

        private final Map<Integer, Set<Integer>> adjacentAreas;

        GameMap(final Map<Integer, Set<Integer>> adjacentAreas) {
            this.adjacentAreas = adjacentAreas;
        }

        /**
         * Checks that the selected areas form a single connected playing zone.
         *
         * @param selected
         *            the area numbers to check
         *
         * @return {@code true} when all selected areas are connected
         */
        public boolean isConnected(final Set<Integer> selected) {
            if (selected.isEmpty()) {
                return true;
            }
            final Deque<Integer> queue = new ArrayDeque<>();
            final Set<Integer> visited = new HashSet<>();
            final int start = selected.iterator().next();
            queue.add(start);
            visited.add(start);
            while (!queue.isEmpty()) {
                final int area = queue.remove();
                for (int neighbour : adjacentAreas.getOrDefault(area, Set.of())) {
                    if (selected.contains(neighbour) && visited.add(neighbour)) {
                        queue.add(neighbour);
                    }
                }
            }
            return visited.size() == selected.size();
        }

        private static Map<Integer, Set<Integer>> adjacency() {
            // Both boards divide the map into a 2x3 grid of directly neighbouring areas.
            return Map.of(1, Set.of(2, 4), 2, Set.of(1, 3, 5), 3, Set.of(2, 6), 4, Set.of(1, 5), 5, Set.of(2, 4, 6), 6,
                    Set.of(3, 5));
        }
    }

    /** Builds the object graph owned by the controller. */
    private static final class GameSetup {

        static final int MIN_PLAYERS = 3; // Against the Trust (2 players) is not implemented.
        static final int MAX_PLAYERS = 6;
        static final int START_MONEY = 50;
        static final int AREAS_ON_MAP = 6;

        private GameSetup() {
        }

        /**
         * Everything the controller owns.
         *
         * @param determinePlayerOrder
         *            player order and final scoring
         * @param auctionPowerPlants
         *            auction phase
         * @param buyingResources
         *            resource buying phase
         * @param buildingHouses
         *            house building phase
         * @param bureaucracy
         *            bureaucracy phase
         * @param checkAndBumpStep
         *            step tracker
         * @param powerPlantMarket
         *            power plant market
         * @param resourceMarket
         *            resource market
         * @param playerBoards
         *            one board per player
         * @param map
         *            the chosen map, or {@code null} for injected tests
         * @param areas
         *            the selected areas, or empty for injected tests
         */
        record Components(DeterminePlayerOrder determinePlayerOrder, AuctionPowerPlants auctionPowerPlants,
                BuyingResources buyingResources, BuildingHouses buildingHouses, Bureaucracy bureaucracy,
                CheckAndBumpStep checkAndBumpStep, PowerPlantMarket powerPlantMarket, ResourceMarket resourceMarket,
                List<PlayerBoardFacade> playerBoards, GameMap map, Set<Integer> areas) {
        }

        static int numberOfAreas(final int players) {
            return switch (players) {
                case 3 -> 3;
                case 4 -> 4;
                case 5, 6 -> 5;
                default -> throw new IllegalArgumentException("Unsupported number of players: " + players);
            };
        }

        /**
         * Returns the resource refill rows for the given player count.
         *
         * @param players
         *            the number of players
         *
         * @return three rows of {coal, oil, garbage, uranium} amounts, one per step
         */
        private static List<List<Integer>> refillRow(final int players) {
            return switch (players) {
                case 3 -> List.of(List.of(4, 2, 1, 1), List.of(5, 3, 2, 1), List.of(3, 4, 3, 1));
                case 4 -> List.of(List.of(5, 3, 2, 1), List.of(6, 4, 3, 2), List.of(4, 5, 4, 2));
                case 5 -> List.of(List.of(5, 4, 3, 2), List.of(7, 5, 3, 3), List.of(5, 6, 5, 2));
                case 6 -> List.of(List.of(7, 5, 3, 2), List.of(9, 6, 5, 3), List.of(6, 7, 6, 3));
                default -> throw new IllegalArgumentException("Unsupported number of players: " + players);
            };
        }

        static Map<Integer, Map<Resource, Integer>> refillingPattern(final int players) {
            final List<List<Integer>> rows = refillRow(players);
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

        private static List<Resource> startingMarketTokens() {
            final List<Resource> tokens = new ArrayList<>();
            tokens.addAll(Collections.nCopies(24, Resource.COAL));
            tokens.addAll(Collections.nCopies(18, Resource.OIL));
            tokens.addAll(Collections.nCopies(9, Resource.GARBAGE));
            tokens.addAll(Collections.nCopies(2, Resource.URANIUM));
            return tokens;
        }

        static Components build(final int players, final GameMap map, final Set<Integer> areas, final Random random) {
            if (players < MIN_PLAYERS || players > MAX_PLAYERS) {
                throw new IllegalArgumentException("Supported number of players is " + MIN_PLAYERS + " to "
                        + MAX_PLAYERS + " (2 players need the 'Against the Trust' rules).");
            }
            if (map == null || areas == null) {
                throw new IllegalArgumentException("Map and playing zone must be specified.");
            }
            for (final Integer area : areas) {
                if (area == null) {
                    throw new IllegalArgumentException("Playing zone must not contain null areas.");
                }
            }
            if (areas.size() != numberOfAreas(players)) {
                throw new IllegalArgumentException(players + " players play on exactly " + numberOfAreas(players)
                        + " areas, got " + areas.size() + ".");
            }
            for (final int area : areas) {
                if (area < 1 || area > AREAS_ON_MAP) {
                    throw new IllegalArgumentException("Area must be 1 to " + AREAS_ON_MAP + ", got " + area + ".");
                }
            }
            if (!map.isConnected(areas)) {
                throw new IllegalArgumentException("The selected areas do not form a connected playing zone.");
            }

            final List<PlayerColor> colors = Arrays.asList(PlayerColor.values()).subList(0, players);

            final PlaceholderResourcePool pool = new PlaceholderResourcePool();
            final ResourceMarket resourceMarket = new ResourceMarket(pool, startingMarketTokens(),
                    refillingPattern(players));
            final PowerPlantMarket powerPlantMarket = new PlaceholderPowerPlantMarket();
            final Towns towns = new PlaceholderTowns();

            final Map<PlayerColor, PlayerBoardFacade> boards = new LinkedHashMap<>();
            for (final PlayerColor color : colors) {
                final PlayerMoney money = new PlaceholderPlayerMoney(START_MONEY);
                final PlayerPowerPlants plants = new PlayerPowerPlantsImpl(new StoreResourcesImpl(),
                        new UsePowerPlantsImpl(), new MaximumNumberOfUsablePowerPlantsImpl());
                final PlayerResources resources = new PlayerResourcesImpl(resourceMarket, money, plants, pool);
                boards.put(color, new PlayerBoardFacadeImpl(money, plants, resources));
            }

            final CheckAndBumpStep step = new CheckAndBumpStepImpl(towns, resourceMarket, powerPlantMarket, colors);
            final DeterminePlayerOrder order = new DeterminePlayerOrderImpl(colors, boards, towns, random);
            final AuctionPowerPlants auction = new PlaceholderAuctionPowerPlants();
            final BuyingResources buying = new BuyingResourcesImpl(boards);
            final BuildingHouses building = new BuildingHousesImpl(boards, towns);
            final Bureaucracy rules = new BureaucracyImpl(boards, resourceMarket, powerPlantMarket, step);

            return new Components(order, auction, buying, building, rules, step, powerPlantMarket, resourceMarket,
                    List.copyOf(boards.values()), map, Set.copyOf(areas));
        }
    }
}
