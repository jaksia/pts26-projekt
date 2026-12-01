package sk.uniba.fmph.dcs.power_grid.phases;

import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Resource;
import sk.uniba.fmph.dcs.power_grid.Variant;

import java.util.List;

/**
 * Phase 3: players buy resources from the resource market in reverse player order.
 */
public interface BuyingResources {

    /**
     * Starts a new buying phase.
     *
     * @param playerOrder
     *            the round's player order, first player first
     */
    void startPhase(List<PlayerColor> playerOrder);

    /**
     * Buys and stores the requested resources.
     * <p>
     * An empty list passes the turn. A rejected purchase leaves the current player free to retry.
     * </p>
     *
     * @param player
     *            the player taking the turn
     * @param resources
     *            the tokens to buy, including repeated tokens of the same type
     *
     * @return the phase status after a successful turn, or the reason the purchase was rejected
     */
    Variant<PhaseStatus, RequestError> buyResources(PlayerColor player, List<Resource> resources);

    /**
     * Returns the serialized resource-buying state.
     *
     * @return the phase state, or an empty string if unavailable
     */
    String getState();
}
