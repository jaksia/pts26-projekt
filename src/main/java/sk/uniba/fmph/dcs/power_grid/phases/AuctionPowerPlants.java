package sk.uniba.fmph.dcs.power_grid.phases;

import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.PowerPlantNumber;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Resource;
import sk.uniba.fmph.dcs.power_grid.Variant;

import java.util.List;

/**
 * Phase 2: players take turns offering power plants for auction. Each player may buy at most one plant per round.
 * <p>
 * A winning bid always adds the plant to the acting player's board. After every completed atomic bidding action,
 * including one that returns {@link PhaseStatus#PHASE_ENDS}, the controller checks that player's
 * {@code isAbovePowerPlantLimit()} flag. If it is set, the controller must require
 * {@link #removePowerPlant(PlayerColor, PowerPlantNumber, List)} from that player before accepting another auction
 * action or advancing to the next phase. The removal itself does not advance the auction, and the plant just won cannot
 * be the one removed.
 * </p>
 */
public interface AuctionPowerPlants {

    /**
     * Starts a new auction phase.
     *
     * @param playerOrder
     *            the round's player order, first player first
     */
    void startPhase(List<PlayerColor> playerOrder);

    /**
     * Offers a plant from the current market and places the opening bid.
     *
     * @param player
     *            the player whose turn it is to offer a plant
     * @param ppn
     *            the plant number
     * @param firstBid
     *            the opening bid in Elektro
     *
     * @return the resulting phase status or the reason the action was rejected
     */
    Variant<PhaseStatus, RequestError> selectPowerPlantToBid(PlayerColor player, PowerPlantNumber ppn, int firstBid);

    /**
     * Opts out of the rest of the auction phase.
     *
     * @param player
     *            the player whose turn it is to offer a plant
     *
     * @return the resulting phase status or the reason the action was rejected
     */
    Variant<PhaseStatus, RequestError> doNotWantPowerPlant(PlayerColor player);

    /**
     * Raises the bid for the plant currently on offer.
     *
     * @param player
     *            the current bidder
     * @param bid
     *            the new bid in Elektro
     *
     * @return the resulting phase status or the reason the bid was rejected
     */
    Variant<PhaseStatus, RequestError> bidForCurrentPowerPlant(PlayerColor player, int bid);

    /**
     * Passes on the current plant, without opting out of later auctions in the phase.
     *
     * @param player
     *            the current bidder
     *
     * @return the resulting phase status or the reason the action was rejected
     */
    Variant<PhaseStatus, RequestError> doNotBidForCurrentPowerPlant(PlayerColor player);

    /**
     * Resolves an above-limit purchase by discarding a previously owned plant.
     *
     * @param player
     *            the buyer who must discard a plant
     * @param ppn
     *            the number of the plant to discard
     * @param resources
     *            the tokens to return to the supply after redistributing fuel to the remaining plants
     *
     * @return the resulting phase status or the reason the discard was rejected
     */
    Variant<PhaseStatus, RequestError> removePowerPlant(PlayerColor player, PowerPlantNumber ppn,
            List<Resource> resources);

    /**
     * Returns the serialized auction state.
     *
     * @return the phase state, or an empty string if unavailable
     */
    String getState();
}
