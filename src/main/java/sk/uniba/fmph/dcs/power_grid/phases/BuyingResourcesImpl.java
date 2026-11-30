package sk.uniba.fmph.dcs.power_grid.phases;

import sk.uniba.fmph.dcs.power_grid.PlayerBoardFacade;
import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Resource;
import sk.uniba.fmph.dcs.power_grid.Variant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Buying phase that delegates the whole purchase transaction to each player's board.
 */
public final class BuyingResourcesImpl implements BuyingResources {
    private final Map<PlayerColor, PlayerBoardFacade> boards;

    private List<PlayerColor> turnOrder = List.of();
    private int currentIndex;
    private boolean active;

    /**
     * Creates a buying phase over the supplied player boards.
     *
     * @param boards
     *            boards indexed by player colour
     */
    public BuyingResourcesImpl(final Map<PlayerColor, PlayerBoardFacade> boards) {
        Objects.requireNonNull(boards, "boards must not be null");

        this.boards = new EnumMap<>(PlayerColor.class);
        for (Map.Entry<PlayerColor, PlayerBoardFacade> entry : boards.entrySet()) {
            this.boards.put(entry.getKey(),
                    Objects.requireNonNull(entry.getValue(), "boards must not contain null values"));
        }
    }

    @Override
    public void startPhase(final List<PlayerColor> playerOrder) {
        Objects.requireNonNull(playerOrder, "playerOrder must not be null");
        if (playerOrder.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("playerOrder must not contain null values");
        }

        List<PlayerColor> reversed = new ArrayList<>(playerOrder);
        Collections.reverse(reversed);
        this.turnOrder = List.copyOf(reversed);
        this.currentIndex = 0;
        this.active = !this.turnOrder.isEmpty();
    }

    @Override
    public Variant<PhaseStatus, RequestError> buyResources(final PlayerColor player, final List<Resource> resources) {
        Objects.requireNonNull(player, "player must not be null");
        Objects.requireNonNull(resources, "resources must not be null");
        if (resources.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("resources must not contain null values");
        }

        if (!active) {
            return error("the buying phase has not been started or is already over");
        }

        if (!player.equals(currentPlayer())) {
            return error("it is " + currentPlayer() + "'s turn, not " + player + "'s");
        }

        final PlayerBoardFacade board = boards.get(player);
        if (board == null) {
            return error("no board found for player " + player);
        }

        // The board owns pricing, payment, market stock, capacity and inventory updates.
        final Optional<RequestError> purchaseError = board.buyResources(resources);
        if (purchaseError.isPresent()) {
            return error(player + " cannot buy " + resources + " (" + purchaseError.get().description() + ")");
        }

        currentIndex++;
        if (currentIndex >= turnOrder.size()) {
            active = false;
            return Variant.success(PhaseStatus.PHASE_ENDS);
        }
        return Variant.success(PhaseStatus.PHASE_CONTINUES);
    }

    /**
     * Returns the player whose turn it is, or {@code null} when the phase is over.
     *
     * @return the current player, or {@code null}
     */
    private PlayerColor currentPlayer() {
        return currentIndex < turnOrder.size() ? turnOrder.get(currentIndex) : null;
    }

    /**
     * Builds a phase-level error for a rejected purchase.
     *
     * @param description
     *            the reason for rejection
     *
     * @return a failed variant describing the error
     */
    private static Variant<PhaseStatus, RequestError> error(final String description) {
        return Variant.failure(new RequestError("Cannot buy resources: " + description));
    }

    @Override
    public String getState() {
        return PhaseStateJson.state("BUY_RESOURCES", active, turnOrder, currentPlayer(), boards);
    }
}
