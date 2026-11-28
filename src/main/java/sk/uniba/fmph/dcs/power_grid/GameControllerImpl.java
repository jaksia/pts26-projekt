package sk.uniba.fmph.dcs.power_grid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import sk.uniba.fmph.dcs.power_grid.phases.*;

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

    private boolean isFirstTurn = true;
    private GamePhase gamePhase;
    private List<PlayerColor> playerOrder;

    public GameControllerImpl(final DeterminePlayerOrder determinePlayerOrder,
            final AuctionPowerPlants auctionPowerPlants, final BuyingResources buyingResources,
            final BuildingHouses buildingHouses, final Bureaucracy bureaucracy, final CheckAndBumpStep checkAndBumpStep,
            final PowerPlantMarket powerPlantMarket, final ResourceMarket resourceMarket,
            final List<PlayerBoardFacade> playerBoards) {
        this.determinePlayerOrder = Objects.requireNonNull(determinePlayerOrder);
        this.auctionPowerPlants = Objects.requireNonNull(auctionPowerPlants);
        this.buyingResources = Objects.requireNonNull(buyingResources);
        this.buildingHouses = Objects.requireNonNull(buildingHouses);
        this.bureaucracy = Objects.requireNonNull(bureaucracy);
        this.checkAndBumpStep = Objects.requireNonNull(checkAndBumpStep);
        this.powerPlantMarket = Objects.requireNonNull(powerPlantMarket);
        this.resourceMarket = Objects.requireNonNull(resourceMarket);
        this.playerBoards = List.copyOf(Objects.requireNonNull(playerBoards));
        if (playerBoards.size() < 2 || playerBoards.size() > 6) {
            throw new IllegalArgumentException("Power Grid is played by 2 to 6 players.");
        }

        // The very first player order is random (DeterminePlayerOrder handles that).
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
        // A player who won an auction while owning 3 plants must get rid of one (max 3).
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
        final StringBuilder sb = new StringBuilder("{");
        sb.append("\"gamePhase\":").append(quote(gamePhase.name()));
        sb.append(",\"step\":").append(checkAndBumpStep.getStep());
        sb.append(",\"isFirstTurn\":").append(isFirstTurn);

        sb.append(",\"playerOrder\":[");
        for (int i = 0; i < playerOrder.size(); i++) {
            sb.append(i > 0 ? "," : "").append(quote(playerOrder.get(i).name()));
        }
        sb.append("]");

        if (gamePhase == GamePhase.GAME_END) {
            sb.append(",\"gameResult\":[");
            final List<PlayerColor> result = determinePlayerOrder.gameResult();
            for (int i = 0; i < result.size(); i++) {
                sb.append(i > 0 ? "," : "").append(quote(result.get(i).name()));
            }
            sb.append("]");
        } else {
            sb.append(",\"phaseState\":").append(quote(currentPhaseState()));
        }

        sb.append(",\"resourceMarket\":").append(quote(String.valueOf(resourceMarket)));
        sb.append(",\"players\":[");
        for (int i = 0; i < playerBoards.size(); i++) {
            sb.append(i > 0 ? "," : "").append(quote(playerBoards.get(i).state()));
        }
        sb.append("]}");
        return sb.toString();
    }

    // Phase management

    // Common handling of every player action: checks the game is not over, the action belongs to the active phase, runs
    // it and moves the game forward.

    private Optional<RequestError> perform(final GamePhase expected, final PlayerColor player,
            final PhaseAction action) {
        if (player == null) {
            return error("Player must be specified.");
        }
        if (gamePhase == GamePhase.GAME_END) {
            return error("The game has already ended.");
        }
        if (gamePhase != expected) {
            return error("Action not allowed now: current phase is " + gamePhase + ", but this action belongs to "
                    + expected + ".");
        }
        return advance(action.run());
    }

    /**
     * Interprets the result of a phase: an error, or a {@link PhaseStatus}. Phases return
     * {@code Variant[PhaseStatus, RequestError]}; this is the only place that needs changing if your Variant type is
     * not a plain Object (see handle()).
     */
    private Optional<RequestError> advance(final Object phaseResult) {
        final Object value = unwrap(phaseResult);
        if (value instanceof RequestError e) {
            return Optional.of(e);
        }
        if (!(value instanceof PhaseStatus status)) {
            throw new IllegalStateException("Unexpected phase result: " + value);
        }
        switch (status) {
            case PHASE_CONTINUES -> {
            }
            case GAME_ENDS -> gamePhase = GamePhase.GAME_END;
            case PHASE_ENDS -> enterNextPhase();
            default -> throw new IllegalStateException("Unknown status " + status);
        }
        return Optional.empty();
    }

    // Hook for a custom Variant/Either wrapper - by default the value is used as is.
    private static Object unwrap(final Object phaseResult) {
        if (phaseResult instanceof Optional<?> opt) {
            return opt.orElseThrow();
        }
        return phaseResult;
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
        // Rules: after the first auction (and only then) the order is determined again,
        // because the initial order was random and everyone now owns one power plant.
        if (isFirstTurn) {
            playerOrder = new ArrayList<>(determinePlayerOrder.reorder());
            isFirstTurn = false;
        }
        // Step 3 card drawn in phase 2, Step 3 begins at the start of phase 3.
        if (powerPlantMarket.isStep3Start()) {
            checkAndBumpStep.checkAndBumpToStep3();
        }
        gamePhase = GamePhase.BUY_RESOURCES;
        buyingResources.startPhase(reversed(playerOrder));
    }

    private void startBuildingHouses() {
        gamePhase = GamePhase.BUY_HOUSES;
        buildingHouses.startPhase(reversed(playerOrder));
    }

    private void startBureaucracy() {
        // Step 2 begins at the start of phase 5 once someone has enough connected cities
        // (if Step 3 would come before Step 2, CheckAndBumpStep performs both changes).
        checkAndBumpStep.checkAndBumpToStep2();
        gamePhase = GamePhase.BUREAUCRACY;
        // Bureaucracy itself knows (via Towns) whether this is the final round; in that
        // case nobody is paid and it answers GameEnds once everybody has reported.
        bureaucracy.startPhase(playerOrder);
    }

    private void startNewRound() {
        // Step 3 card drawn in phase 5, Step 3 begins in the next round.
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

    private static List<PlayerColor> reversed(final List<PlayerColor> order) {
        final List<PlayerColor> copy = new ArrayList<>(order);
        Collections.reverse(copy);
        return copy;
    }

    /**
     * AuctionPowerPlants.bidForCurrentPowerPlant/doNotBidForCurrentPowerPlant take an int playerId (unlike the other
     * methods, which take PlayerColor). Adjust this conversion to whatever the auction expects, or better, change those
     * two methods to take PlayerColor.
     */
    private static int playerId(final PlayerColor player) {
        return player.ordinal();
    }

    private static Optional<RequestError> error(final String description) {
        return Optional.of(new RequestError(description));
    }

    private static String quote(final String s) {
        final StringBuilder sb = new StringBuilder("\"");
        for (final char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    @FunctionalInterface
    private interface PhaseAction {
        Object run();
    }
}
