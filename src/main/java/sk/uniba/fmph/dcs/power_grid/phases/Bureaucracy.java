package sk.uniba.fmph.dcs.power_grid.phases;

import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.PowerPlantNumber;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Resource;
import sk.uniba.fmph.dcs.power_grid.Variant;

import java.util.List;

/**
 * Phase 5 for a continuing game: players produce electricity and receive income, then the markets are updated.
 * <p>
 * Final scoring is handled by {@link DeterminePlayerOrder#gameResult()}.
 * </p>
 */
public interface Bureaucracy {

    /**
     * Checks whether Step 2 begins, then starts the phase in forward player order.
     *
     * @param playerOrder
     *            the round's player order, first player first
     */
    void startPhase(List<PlayerColor> playerOrder);

    /**
     * Uses the selected plants and pays for the cities supplied.
     * <p>
     * Supplying no cities earns the minimum payment of 10 Elektro. The last successful turn refills the resource market
     * before updating the power plant market. A rejected request does not advance the turn.
     * </p>
     *
     * @param player
     *            the player taking the turn
     * @param ppns
     *            the numbers of the plants to use
     * @param resourcesToBurn
     *            the fuel tokens to spend on those plants
     *
     * @return the phase status after a successful turn, or the reason plant use was rejected
     */
    Variant<PhaseStatus, RequestError> usePowerPlants(PlayerColor player, List<PowerPlantNumber> ppns,
            List<Resource> resourcesToBurn);

    /**
     * Returns the serialized bureaucracy state.
     *
     * @return the phase state, or an empty string if unavailable
     */
    String getState();
}
