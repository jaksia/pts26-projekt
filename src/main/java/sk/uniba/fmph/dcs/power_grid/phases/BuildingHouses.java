package sk.uniba.fmph.dcs.power_grid.phases;

import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Variant;

import java.util.List;

/**
 * Phase 4: players expand their networks in reverse player order.
 */
public interface BuildingHouses {

    /**
     * Starts a new building phase and sets the game-end threshold for the player count.
     *
     * @param playerOrder
     *            the round's player order, first player first
     */
    void startPhase(List<PlayerColor> playerOrder);

    /**
     * Builds the requested houses and charges their building and connection costs.
     * <p>
     * An empty list passes the turn. A rejected order does not advance the turn. If any player reaches the game-end
     * threshold, all remaining players still take their building turns before the phase signals final scoring.
     * </p>
     *
     * @param player
     *            the player taking the turn
     * @param townNames
     *            the city ids in the order they should be connected
     *
     * @return the phase status (including {@link PhaseStatus#GAME_ENDS} on the final turn), or the rejection reason
     */
    Variant<PhaseStatus, RequestError> buyHouses(PlayerColor player, List<String> townNames);

    /**
     * Returns the serialized building state.
     *
     * @return the phase state, or an empty string if unavailable
     */
    String getState();
}
