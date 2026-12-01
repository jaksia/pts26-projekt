package sk.uniba.fmph.dcs.power_grid;

import java.util.ArrayList;
import java.util.EnumMap;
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
import sk.uniba.fmph.dcs.power_grid.phases.BuyingResources;
import sk.uniba.fmph.dcs.power_grid.phases.Bureaucracy;
import sk.uniba.fmph.dcs.power_grid.phases.DeterminePlayerOrder;
import sk.uniba.fmph.dcs.power_grid.phases.PhaseStatus;

/**
 * Runs one Power Grid game as a phase machine.
 * <p>
 * The controller owns only the flow of play: the current phase, player order and the auction removal gate. Everything
 * else is built by {@link GameSetup} on the first move. It therefore never constructs markets, boards, map graphs or
 * connection costs; it just starts and advances phases.
 * </p>
 * <p>
 * Round order is auction, resources, houses, bureaucracy. After each completed bidding action, including the last one,
 * a player above the plant limit must remove a plant before play continues. The just-won plant is never a valid removal
 * choice.
 * </p>
 */
public final class GameControllerImpl implements GameController {

    private static final int NUCLEAR_POWER_PLANT_NUMBER = 39;

    private final GameSetup setup;
    private final GameSetup.Config config;

    // Filled in once, on the first move.
    private GameSetup.Result game;
    private DeterminePlayerOrder determinePlayerOrder;
    private AuctionPowerPlants auctionPowerPlants;
    private BuyingResources buyingResources;
    private BuildingHouses buildingHouses;
    private Bureaucracy bureaucracy;
    private CheckAndBumpStep checkAndBumpStep;
    private PowerPlantMarket powerPlantMarket;
    private ResourceMarket resourceMarket;
    private Towns towns;
    private EnumMap<PlayerColor, PlayerBoardFacade> boardsByColor = new EnumMap<>(PlayerColor.class);
    private String mapName = "";
    private Set<Integer> areas = Set.of();

    private GamePhase gamePhase;
    private List<PlayerColor> playerOrder = List.of();
    private PlayerColor pendingRemovalPlayer;
    private Variant<PhaseStatus, RequestError> pendingAuctionResult;
    private boolean firstRoundOrderDetermined;

    /**
     * Creates a game on one of the official maps; setup still waits for the first move.
     *
     * @param numberOfPlayers
     *            players taking part (3 to 6)
     * @param map
     *            official map to play on
     * @param areas
     *            region numbers forming the playing zone
     */
    public GameControllerImpl(final int numberOfPlayers, final MapGraph map, final Set<Integer> areas) {
        this(new DefaultGameSetup(), new GameSetup.Config(numberOfPlayers, map, areas, new Random()));
    }

    /**
     * Constructor for tests and alternative setups.
     *
     * @param setup
     *            the composition root called on the first move
     * @param config
     *            parameters passed to that setup
     */
    public GameControllerImpl(final GameSetup setup, final GameSetup.Config config) {
        this.setup = Objects.requireNonNull(setup, "setup");
        this.config = Objects.requireNonNull(config, "config");
    }

    @Override
    public int numberOfPlayers() {
        return config.numberOfPlayers();
    }

    @Override
    public Optional<RequestError> selectPowerPlantToBid(final PlayerColor player, final PowerPlantNumber ppn,
            final int firstBid) {
        ensureStarted();
        return auctionAction(player, () -> auctionPowerPlants.selectPowerPlantToBid(player, ppn, firstBid),
                () -> applyNuclearPhaseOut(ppn));
    }

    @Override
    public Optional<RequestError> doNotWantPowerPlant(final PlayerColor player) {
        ensureStarted();
        return auctionAction(player, () -> auctionPowerPlants.doNotWantPowerPlant(player));
    }

    @Override
    public Optional<RequestError> bidForCurrentPowerPlant(final PlayerColor player, final int bid) {
        ensureStarted();
        return auctionAction(player, () -> auctionPowerPlants.bidForCurrentPowerPlant(player, bid));
    }

    @Override
    public Optional<RequestError> doNotBidForCurrentPowerPlant(final PlayerColor player) {
        ensureStarted();
        return auctionAction(player, () -> auctionPowerPlants.doNotBidForCurrentPowerPlant(player));
    }

    @Override
    public Optional<RequestError> removePowerPlant(final PlayerColor player, final PowerPlantNumber ppn,
            final List<Resource> resources) {
        ensureStarted();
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
        if (boardsByColor.get(player).isAbovePowerPlantLimit()) {
            return Optional.empty();
        }

        final Variant<PhaseStatus, RequestError> deferred = pendingAuctionResult;
        pendingRemovalPlayer = null;
        pendingAuctionResult = null;
        // Removal never advances the auction; it releases the result of the bidding action instead.
        return advance(deferred == null ? result : deferred);
    }

    @Override
    public Optional<RequestError> buyResources(final PlayerColor player, final List<Resource> resources) {
        ensureStarted();
        return perform(GamePhase.BUY_RESOURCES, player, () -> buyingResources.buyResources(player, resources));
    }

    @Override
    public Optional<RequestError> buyHouses(final PlayerColor player, final List<String> townNames) {
        ensureStarted();
        // An empty town list is the player's way of ending the turn.
        return perform(GamePhase.BUY_HOUSES, player, () -> buildingHouses.buyHouses(player, townNames));
    }

    @Override
    public Optional<RequestError> usePowerPlants(final PlayerColor player, final List<PowerPlantNumber> ppns,
            final List<Resource> resourcesToBurn) {
        ensureStarted();
        return perform(GamePhase.BUREAUCRACY, player, () -> bureaucracy.usePowerPlants(player, ppns, resourcesToBurn));
    }

    @Override
    public String getState() {
        // Reading state must not start a game; only a player action may call setup.
        if (game == null) {
            return new JSONObject().put("gamePhase", "NOT_STARTED").put("step", 1).put("playerOrder", new JSONArray())
                    .put("map", "").put("areas", new JSONArray()).put("resourceMarket", new JSONObject())
                    .put("towns", new JSONObject()).put("powerPlantMarket", new JSONObject())
                    .put("players", new JSONObject()).toString();
        }

        final JSONObject state = new JSONObject();
        state.put("gamePhase", gamePhase.name());
        state.put("step", checkAndBumpStep.getStep());

        final JSONArray order = new JSONArray();
        playerOrder.forEach(order::put);
        state.put("playerOrder", order);
        state.put("map", mapName);

        final JSONArray selectedAreas = new JSONArray();
        areas.stream().sorted().forEach(selectedAreas::put);
        state.put("areas", selectedAreas);

        if (gamePhase == GamePhase.GAME_END) {
            final JSONArray result = new JSONArray();
            determinePlayerOrder.gameResult().forEach(result::put);
            state.put("gameResult", result);
        } else {
            state.put("phaseState", currentPhaseState());
        }

        state.put("resourceMarket", new JSONObject(resourceMarket.toString()));
        state.put("towns", new JSONObject(towns.toString()));
        state.put("powerPlantMarket", new JSONObject(powerPlantMarket.toString()));

        final JSONObject players = new JSONObject();
        for (PlayerColor color : PlayerColor.values()) {
            final PlayerBoardFacade board = boardsByColor.get(color);
            if (board != null) {
                players.put(color.name(), new JSONObject(board.state()));
            }
        }
        state.put("players", players);
        return state.toString();
    }

    /**
     * Calls setup once and starts the auction before the triggering move is processed.
     *
     * @return the built object graph
     */
    private GameSetup.Result ensureStarted() {
        if (game != null) {
            return game;
        }

        final GameSetup.Result parts = Objects.requireNonNull(setup.create(config), "setup result");
        determinePlayerOrder = require(parts.order(), "order");
        auctionPowerPlants = require(parts.auction(), "auction");
        buyingResources = require(parts.buyingResources(), "buyingResources");
        buildingHouses = require(parts.buildingHouses(), "buildingHouses");
        bureaucracy = require(parts.bureaucracy(), "bureaucracy");
        checkAndBumpStep = require(parts.step(), "step");
        powerPlantMarket = require(parts.plantMarket(), "plantMarket");
        resourceMarket = require(parts.resourceMarket(), "resourceMarket");
        towns = require(parts.towns(), "towns");
        boardsByColor = new EnumMap<>(require(parts.boards(), "boards"));
        mapName = require(parts.mapName(), "mapName");
        areas = Set.copyOf(require(parts.areas(), "areas"));
        playerOrder = List.copyOf(require(parts.initialPlayerOrder(), "initialPlayerOrder"));

        startAuction();
        game = parts;
        return parts;
    }

    private Optional<RequestError> auctionAction(final PlayerColor player, final PhaseAction action) {
        return auctionAction(player, action, () -> {
        });
    }

    private Optional<RequestError> auctionAction(final PlayerColor player, final PhaseAction action,
            final Runnable afterSuccess) {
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
        afterSuccess.run();

        // A bidding action may be performed by a player who passes while another player wins the auction, so the
        // over-limit gate must inspect every board rather than only the acting player's board.
        PlayerColor playerNeedingRemoval = null;
        for (Map.Entry<PlayerColor, PlayerBoardFacade> entry : boardsByColor.entrySet()) {
            if (entry.getValue().isAbovePowerPlantLimit()) {
                if (playerNeedingRemoval != null) {
                    throw new IllegalStateException("Multiple players are above the power plant limit.");
                }
                playerNeedingRemoval = entry.getKey();
            }
        }
        if (playerNeedingRemoval != null) {
            // Keep the phase result; the transition happens after the forced removal.
            pendingRemovalPlayer = playerNeedingRemoval;
            pendingAuctionResult = result;
            return Optional.empty();
        }
        return advance(result);
    }

    private void applyNuclearPhaseOut(final PowerPlantNumber ppn) {
        if (ppn != null && ppn.number() == NUCLEAR_POWER_PLANT_NUMBER && MapGraph.germany().name().equals(mapName)) {
            resourceMarket.disableUraniumRefill();
        }
    }

    private Optional<RequestError> perform(final GamePhase expected, final PlayerColor player,
            final PhaseAction action) {
        final Optional<RequestError> rejection = checkAction(expected, player);
        if (rejection.isPresent()) {
            return rejection;
        }
        return advance(action.run());
    }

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
        // A Step 3 card drawn in the auction takes effect immediately.
        if (powerPlantMarket.isStep3Start()) {
            checkAndBumpStep.checkAndBumpToStep3();
        }
        // The first round starts with a random order; after its auction the order is determined once more (p. 5).
        if (!firstRoundOrderDetermined) {
            firstRoundOrderDetermined = true;
            playerOrder = List.copyOf(determinePlayerOrder.reorder());
        }
        gamePhase = GamePhase.BUY_RESOURCES;
        // BuyingResourcesImpl reverses the order itself; pass the current order unchanged.
        buyingResources.startPhase(playerOrder);
    }

    private void startBuildingHouses() {
        gamePhase = GamePhase.BUY_HOUSES;
        // BuildingHousesImpl reverses the order itself.
        buildingHouses.startPhase(playerOrder);
    }

    private void startBureaucracy() {
        gamePhase = GamePhase.BUREAUCRACY;
        // BureaucracyImpl performs the Step 2 check when the phase starts.
        bureaucracy.startPhase(playerOrder);
    }

    private void startNewRound() {
        // A Step 3 card drawn in bureaucracy takes effect at the start of the next round.
        if (powerPlantMarket.isStep3Start()) {
            checkAndBumpStep.checkAndBumpToStep3();
        }
        playerOrder = new ArrayList<>(determinePlayerOrder.reorder());
        startAuction();
    }

    /**
     * Returns the current phase state as a JSON object, ready for direct embedding into the top-level game state.
     * <p>
     * Phases serialize their own state as a JSON object string. An empty state (for example the current no-op auction)
     * is reported as an empty object so that {@code phaseState} always has one stable type.
     * </p>
     *
     * @return the serialized phase state
     */
    private JSONObject currentPhaseState() {
        final String phaseState = switch (gamePhase) {
            case AUCTION_POWER_PLANTS -> auctionPowerPlants.getState();
            case BUY_RESOURCES -> buyingResources.getState();
            case BUY_HOUSES -> buildingHouses.getState();
            case BUREAUCRACY -> bureaucracy.getState();
            case GAME_END -> "";
        };
        return phaseState == null || phaseState.isBlank() ? new JSONObject() : new JSONObject(phaseState);
    }

    private static <T> T require(final T value, final String name) {
        return Objects.requireNonNull(value, name + " must not be null");
    }

    private static Optional<RequestError> error(final String description) {
        return Optional.of(new RequestError(description));
    }

    @FunctionalInterface
    private interface PhaseAction {
        Variant<PhaseStatus, RequestError> run();
    }
}
