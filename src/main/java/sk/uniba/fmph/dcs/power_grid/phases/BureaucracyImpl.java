package sk.uniba.fmph.dcs.power_grid.phases;

import sk.uniba.fmph.dcs.power_grid.CheckAndBumpStep;
import sk.uniba.fmph.dcs.power_grid.PlayerBoardFacade;
import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.PowerPlantMarket;
import sk.uniba.fmph.dcs.power_grid.PowerPlantNumber;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Resource;
import sk.uniba.fmph.dcs.power_grid.ResourceMarket;
import sk.uniba.fmph.dcs.power_grid.Variant;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Coordinates production and market updates while the player boards handle fuel and income.
 */
public final class BureaucracyImpl implements Bureaucracy {
    private final Map<PlayerColor, PlayerBoardFacade> boards;
    private final ResourceMarket market;
    private final PowerPlantMarket powerPlantMarket;
    private final CheckAndBumpStep checkAndBumpStep;

    private List<PlayerColor> turnOrder = List.of();
    private int currentIndex;
    private boolean active;

    /**
     * Creates the regular Bureaucracy phase.
     *
     * @param boards
     *            player boards, indexed by colour
     * @param market
     *            the resource market to refill after all production turns
     * @param powerPlantMarket
     *            the power plant market to update after the refill
     * @param checkAndBumpStep
     *            the tracker that checks for Step 2 at phase start
     */
    public BureaucracyImpl(final Map<PlayerColor, PlayerBoardFacade> boards, final ResourceMarket market,
            final PowerPlantMarket powerPlantMarket, final CheckAndBumpStep checkAndBumpStep) {
        Objects.requireNonNull(boards, "boards must not be null");
        Objects.requireNonNull(market, "market must not be null");
        Objects.requireNonNull(powerPlantMarket, "powerPlantMarket must not be null");
        Objects.requireNonNull(checkAndBumpStep, "step tracker must not be null");

        this.boards = new EnumMap<>(PlayerColor.class);
        for (Map.Entry<PlayerColor, PlayerBoardFacade> entry : boards.entrySet()) {
            this.boards.put(entry.getKey(),
                    Objects.requireNonNull(entry.getValue(), "boards must not contain null values"));
        }
        this.market = market;
        this.powerPlantMarket = powerPlantMarket;
        this.checkAndBumpStep = checkAndBumpStep;
    }

    @Override
    public void startPhase(final List<PlayerColor> playerOrder) {
        Objects.requireNonNull(playerOrder, "playerOrder must not be null");
        if (playerOrder.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("playerOrder must not contain null values");
        }

        checkAndBumpStep.checkAndBumpToStep2();

        this.turnOrder = List.copyOf(playerOrder);
        this.currentIndex = 0;
        this.active = !this.turnOrder.isEmpty();
    }

    @Override
    public Variant<PhaseStatus, RequestError> usePowerPlants(final PlayerColor player,
            final List<PowerPlantNumber> ppns, final List<Resource> resourcesToBurn) {
        Objects.requireNonNull(player, "player must not be null");
        Objects.requireNonNull(ppns, "ppns must not be null");
        if (ppns.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("ppns must not contain null values");
        }

        Objects.requireNonNull(resourcesToBurn, "resourcesToBurn must not be null");
        if (resourcesToBurn.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("resourcesToBurn must not contain null values");
        }

        if (!active) {
            return error("the bureaucracy phase has not been started or is already over");
        }

        if (!player.equals(currentPlayer())) {
            return error("it is " + currentPlayer() + "'s turn, not " + player + "'s");
        }

        final PlayerBoardFacade board = boards.get(player);
        if (board == null) {
            return error("no board found for player " + player);
        }

        final Optional<RequestError> useError = board.usePowerPlants(player, ppns, resourcesToBurn);
        if (useError.isPresent()) {
            return error(player + " cannot use power plants " + ppns + " with " + resourcesToBurn + " ("
                    + useError.get().description() + ")");
        }

        currentIndex++;
        if (currentIndex < turnOrder.size()) {
            return Variant.success(PhaseStatus.PHASE_CONTINUES);
        }

        market.refill();
        powerPlantMarket.prepareNextTurn();

        active = false;
        return Variant.success(PhaseStatus.PHASE_ENDS);
    }

    @Override
    public String getState() {
        return PhaseStateJson.state("BUREAUCRACY", active, turnOrder, currentPlayer());
    }

    private PlayerColor currentPlayer() {
        return currentIndex < turnOrder.size() ? turnOrder.get(currentIndex) : null;
    }

    private static Variant<PhaseStatus, RequestError> error(final String description) {
        return Variant.failure(new RequestError("Cannot use power plants: " + description));
    }
}
