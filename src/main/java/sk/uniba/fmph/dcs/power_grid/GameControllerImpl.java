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
 * when a phase reports {@link PhaseStatus#PHASE_ENDS}. Collaborators that are not implemented on this branch are
 * represented by silent placeholders inside this class; they carry no game state and only allow the controller to be
 * constructed and exercised.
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

    private boolean isFirstTurn = true;
    private boolean isFinalScoringRound = false;
    private GamePhase gamePhase;
    private List<PlayerColor> playerOrder;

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

        // The very first player order is random; DeterminePlayerOrder handles that.
        this.playerOrder = new ArrayList<>(determinePlayerOrder.reorder());
        startAuction();
    }

    // Phase 2

    @Override
    public synchronized Optional<RequestError> selectPowerPlantToBid(final PlayerColor player,
            final PowerPlantNumber ppn, final int firstBid) {
        return perform(GamePhase.AUCTION_POWER_PLANTS, player,
                () -> auctionPowerPlants.selectPowerPlantToBid(player, ppn, firstBid));
    }

    @Override
    public synchronized Optional<RequestError> doNotWantPowerPlant(final PlayerColor player) {
        // In the first round nobody may opt out - AuctionPowerPlants enforces it.
        return perform(GamePhase.AUCTION_POWER_PLANTS, player, () -> auctionPowerPlants.doNotWantPowerPlant(player));
    }

    @Override
    public synchronized Optional<RequestError> bidForCurrentPowerPlant(final PlayerColor player, final int bid) {
        return perform(GamePhase.AUCTION_POWER_PLANTS, player,
                () -> auctionPowerPlants.bidForCurrentPowerPlant(playerId(player), bid));
    }

    @Override
    public synchronized Optional<RequestError> doNotBidForCurrentPowerPlant(final PlayerColor player) {
        return perform(GamePhase.AUCTION_POWER_PLANTS, player,
                () -> auctionPowerPlants.doNotBidForCurrentPowerPlant(playerId(player)));
    }

    @Override
    public synchronized Optional<RequestError> removePowerPlant(final PlayerColor player, final PowerPlantNumber ppn,
            final List<Resource> resources) {
        // A player who won an auction while owning three plants must scrap one.
        return perform(GamePhase.AUCTION_POWER_PLANTS, player,
                () -> auctionPowerPlants.removePowerPlant(player, ppn, resources));
    }

    // Phase 3

    @Override
    public synchronized Optional<RequestError> buyResources(final PlayerColor player,
            final List<Resource> removedResources) {
        return perform(GamePhase.BUY_RESOURCES, player, () -> buyingResources.buyResources(player, removedResources));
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
        state.put("isFirstTurn", isFirstTurn);
        state.put("isFinalScoringRound", isFinalScoringRound);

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
     * Common handling of every player action: checks the game is not over, that the action belongs to the active phase,
     * that the player takes part in this game, runs the action and advances the game.
     */
    private Optional<RequestError> perform(final GamePhase expected, final PlayerColor player,
            final PhaseAction action) {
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
        return advance(action.run());
    }

    /** Interprets the result of a phase and advances the game accordingly. */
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
            case GAME_ENDS -> enterGameEnd();
        }
        return Optional.empty();
    }

    /**
     * A win is triggered during the building phase. The rules still give every player one final bureaucracy turn
     * (without income) before the final scoring is reported.
     */
    private void enterGameEnd() {
        if (gamePhase == GamePhase.BUY_HOUSES) {
            startFinalBureaucracy();
        } else {
            gamePhase = GamePhase.GAME_END;
        }
    }

    private void enterNextPhase() {
        switch (gamePhase) {
            case AUCTION_POWER_PLANTS -> afterAuction();
            case BUY_RESOURCES -> startBuildingHouses();
            case BUY_HOUSES -> startBureaucracy();
            case BUREAUCRACY -> {
                if (isFinalScoringRound) {
                    gamePhase = GamePhase.GAME_END;
                } else {
                    startNewRound();
                }
            }
            default -> throw new IllegalStateException("No phase follows " + gamePhase);
        }
    }

    private void startAuction() {
        isFinalScoringRound = false;
        gamePhase = GamePhase.AUCTION_POWER_PLANTS;
        auctionPowerPlants.startPhase(playerOrder);
    }

    private void afterAuction() {
        // The initial order was random; after the first auction it is determined by the players' plants.
        if (isFirstTurn) {
            playerOrder = new ArrayList<>(determinePlayerOrder.reorder());
            isFirstTurn = false;
        }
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
        isFinalScoringRound = false;
        gamePhase = GamePhase.BUREAUCRACY;
        // BureaucracyImpl performs the Step 2 check at the start of the phase.
        bureaucracy.startPhase(playerOrder);
    }

    private void startFinalBureaucracy() {
        isFinalScoringRound = true;
        gamePhase = GamePhase.BUREAUCRACY;
        bureaucracy.startFinalPhase(playerOrder);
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

        /** True when the selected areas form a single connected playing zone. */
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

        /** Everything the controller owns. */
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

        /** Resource refill per step: {coal, oil, garbage, uranium}. */
        private static int[][] refillRow(final int players) {
            return switch (players) {
                case 3 -> new int[][] { { 4, 2, 1, 1 }, { 5, 3, 2, 1 }, { 3, 4, 3, 1 } };
                case 4 -> new int[][] { { 5, 3, 2, 1 }, { 6, 4, 3, 2 }, { 4, 5, 4, 2 } };
                case 5 -> new int[][] { { 5, 4, 3, 2 }, { 7, 5, 3, 3 }, { 5, 6, 5, 2 } };
                case 6 -> new int[][] { { 7, 5, 3, 2 }, { 9, 6, 5, 3 }, { 6, 7, 6, 3 } };
                default -> throw new IllegalArgumentException("Unsupported number of players: " + players);
            };
        }

        static Map<Integer, Map<Resource, Integer>> refillingPattern(final int players) {
            final int[][] rows = refillRow(players);
            final Map<Integer, Map<Resource, Integer>> pattern = new LinkedHashMap<>();
            for (int step = 1; step <= 3; step++) {
                final Map<Resource, Integer> amounts = new EnumMap<>(Resource.class);
                amounts.put(Resource.COAL, rows[step - 1][0]);
                amounts.put(Resource.OIL, rows[step - 1][1]);
                amounts.put(Resource.GARBAGE, rows[step - 1][2]);
                amounts.put(Resource.URANIUM, rows[step - 1][3]);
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
                final PlayerMoney money = new PlaceholderPlayerMoney();
                final PlayerPowerPlants plants = new PlayerPowerPlantsImpl(new StoreResourcesImpl(),
                        new UsePowerPlantsImpl(), new MaximumNumberOfUsablePowerPlantsImpl());
                final PlayerResources resources = new PlayerResourcesImpl(resourceMarket, money, plants, pool);
                boards.put(color, new PlaceholderPlayerBoardFacade(money, plants, resources));
            }

            final CheckAndBumpStep step = new CheckAndBumpStepImpl(towns, resourceMarket, powerPlantMarket, colors);
            final DeterminePlayerOrder order = new DeterminePlayerOrderImpl(colors, boards, towns, random);
            final AuctionPowerPlants auction = new PlaceholderAuctionPowerPlants();
            final BuyingResources buying = new BuyingResourcesImpl(boards, resourceMarket);
            final BuildingHouses building = new BuildingHousesImpl(boards, towns);
            final Bureaucracy rules = new BureaucracyImpl(boards, resourceMarket, powerPlantMarket, step);

            return new Components(order, auction, buying, building, rules, step, powerPlantMarket, resourceMarket,
                    List.copyOf(boards.values()), map, Set.copyOf(areas));
        }
    }

    // Silent placeholders for collaborators that are not implemented on this branch. They intentionally
    // perform no game logic; they only let the controller be constructed and driven through its phases.

    private static final class PlaceholderResourcePool implements ResourcePool, InterfaceResourcePoolResourceMarket {

        @Override
        public boolean canTakeResourcesFromStorageSpace(final List<Resource> resources) {
            return false;
        }

        @Override
        public void getFromStorageSpace(final List<Resource> resources) {
            // No-op placeholder.
        }

        @Override
        public List<Resource> takeResources(final List<Resource> resources) {
            return List.of();
        }

        @Override
        public void putResources(final List<Resource> resources) {
            // No-op placeholder.
        }

        @Override
        public String getStateString() {
            return "{}";
        }

        @Override
        public String toString() {
            return "{}";
        }
    }

    private static final class PlaceholderPlayerMoney implements PlayerMoney {

        @Override
        public boolean hasEnoughMoney(final int amount) {
            return false;
        }

        @Override
        public void receiveMoney(final int numberOfTowns) {
            // No-op placeholder.
        }

        @Override
        public void spendMoney(final int amount) {
            // No-op placeholder.
        }
    }

    private static final class PlaceholderPowerPlantMarket implements PowerPlantMarket {

        @Override
        public Optional<RequestError> canTakePowerPlant(final PowerPlantNumber ppn, final int price) {
            return Optional.empty();
        }

        @Override
        public PowerPlant takePowerPlant(final PowerPlantNumber ppn) {
            return new PowerPlant(new PowerPlantNumber(3), List.of(), 0, 1);
        }

        @Override
        public void removeDiscountedPowerPlant(final int value) {
            // No-op placeholder.
        }

        @Override
        public void removePowerPlantsCheaperThan(final int value) {
            // No-op placeholder.
        }

        @Override
        public void prepareNextTurn() {
            // No-op placeholder.
        }

        @Override
        public boolean isStep3Start() {
            return false;
        }

        @Override
        public void startStep2() {
            // No-op placeholder.
        }

        @Override
        public void startStep3() {
            // No-op placeholder.
        }
    }

    private static final class PlaceholderTowns implements Towns {

        @Override
        public Variant<Integer, RequestError> buyHouses(final PlayerColor player, final List<String> townNames,
                final int maxMoney) {
            return Variant.success(0);
        }

        @Override
        public int getNumberOfHouses(final PlayerColor player) {
            return 0;
        }

        @Override
        public int getMaxNumberOfHouses() {
            return 0;
        }

        @Override
        public void startStep2() {
            // No-op placeholder.
        }

        @Override
        public void startStep3() {
            // No-op placeholder.
        }
    }

    private static final class PlaceholderAuctionPowerPlants implements AuctionPowerPlants {

        @Override
        public void startPhase(final List<PlayerColor> playerOrder) {
            // No-op placeholder.
        }

        @Override
        public Variant<PhaseStatus, RequestError> selectPowerPlantToBid(final PlayerColor player,
                final PowerPlantNumber ppn, final int firstBid) {
            return Variant.success(PhaseStatus.PHASE_ENDS);
        }

        @Override
        public Variant<PhaseStatus, RequestError> doNotWantPowerPlant(final PlayerColor player) {
            return Variant.success(PhaseStatus.PHASE_ENDS);
        }

        @Override
        public Variant<PhaseStatus, RequestError> bidForCurrentPowerPlant(final int playerId, final int bid) {
            return Variant.success(PhaseStatus.PHASE_ENDS);
        }

        @Override
        public Variant<PhaseStatus, RequestError> doNotBidForCurrentPowerPlant(final int playerId) {
            return Variant.success(PhaseStatus.PHASE_ENDS);
        }

        @Override
        public Variant<PhaseStatus, RequestError> removePowerPlant(final PlayerColor player, final PowerPlantNumber ppn,
                final List<Resource> resources) {
            return Variant.success(PhaseStatus.PHASE_ENDS);
        }

        @Override
        public String getState() {
            return "";
        }
    }

    private static final class PlaceholderPlayerBoardFacade implements PlayerBoardFacade {

        @SuppressWarnings("unused")
        private final PlayerMoney money;
        @SuppressWarnings("unused")
        private final PlayerPowerPlants plants;
        @SuppressWarnings("unused")
        private final PlayerResources resources;

        PlaceholderPlayerBoardFacade(final PlayerMoney money, final PlayerPowerPlants plants,
                final PlayerResources resources) {
            this.money = money;
            this.plants = plants;
            this.resources = resources;
        }

        @Override
        public PowerPlantNumber bestPowerPlantNumber() {
            return new PowerPlantNumber(3);
        }

        @Override
        public int outstandingMoney() {
            return 0;
        }

        @Override
        public void spendMoney(final int amount) {
            // No-op placeholder.
        }

        @Override
        public int numberOfConnectableCities() {
            return 0;
        }

        @Override
        public boolean hasEnoughMoney(final int amount) {
            return false;
        }

        @Override
        public boolean receivePowerPlant(final PowerPlantNumber ppn, final int price) {
            return false;
        }

        @Override
        public Optional<RequestError> removePowerPlant(final PowerPlantNumber ppn,
                final List<Resource> removedResources) {
            return Optional.empty();
        }

        @Override
        public Optional<RequestError> buyResources(final List<Resource> resources) {
            return Optional.empty();
        }

        @Override
        public Optional<RequestError> buyPowerPlant(final List<PowerPlantNumber> ppns,
                final List<Resource> resourcesToBurn) {
            return Optional.empty();
        }

        @Override
        public Optional<RequestError> usePowerPlants(final PlayerColor player, final List<PowerPlantNumber> ppns,
                final List<Resource> resourcesToBurn) {
            return Optional.empty();
        }

        @Override
        public Optional<RequestError> usePowerPlantsForFinalScoring(final PlayerColor player,
                final List<PowerPlantNumber> ppns, final List<Resource> resourcesToBurn) {
            return Optional.empty();
        }

        @Override
        public String state() {
            return "{}";
        }
    }
}
