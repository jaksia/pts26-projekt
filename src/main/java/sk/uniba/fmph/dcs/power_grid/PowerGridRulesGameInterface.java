package sk.uniba.fmph.dcs.power_grid;

import java.util.List;

/**
 * External interface for the Power Grid rules component.
 * <p>
 * Each method performs one game action and returns the resulting serialized state, or an error explaining why the
 * action was rejected.
 * </p>
 * <p>
 * A {@code playerId} is the 0-based index of the player's {@link PlayerColor}. Resources are encoded as a string, where
 * {@code C} stands for one coal, {@code O} for one oil, {@code G} for one garbage and {@code U} for one uranium.
 * </p>
 * <p>
 * {@link #bidForCurrentPowerPlant(int, int)} can finish the bidding when nobody else can bid. Similarly,
 * {@link #doNotBidForCurrentPowerPlant(int)} may end the bidding process. Auctioning a plant always adds it to the
 * acting player's board. After every completed atomic bidding action, including the final one, the controller checks
 * that player's over-limit flag and requires {@link #removePowerPlant(int, int, String)} before another auction action
 * or the next phase is processed. The plant just won cannot be the one removed.
 * </p>
 */
public interface PowerGridRulesGameInterface {

    /**
     * Selects a plant and opens the bidding for it.
     *
     * @param playerId
     *            the 0-based id of the selecting player
     * @param powerPlantNumber
     *            the plant to auction
     * @param firstBid
     *            the opening bid
     *
     * @return the new game state, or an error if the selection is not allowed
     */
    Variant<SerializedGameState, RequestError> selectPowerPlantToBid(int playerId, int powerPlantNumber, int firstBid);

    /**
     * Declines the offered plant.
     *
     * @param playerId
     *            the 0-based id of the declining player
     *
     * @return the new game state, or an error if the decline is not allowed
     */
    Variant<SerializedGameState, RequestError> doNotWantPowerPlant(int playerId);

    /**
     * Raises the bid for the current plant.
     *
     * @param playerId
     *            the 0-based id of the bidding player
     * @param bid
     *            the new bid
     *
     * @return the new game state, or an error if the bid is not allowed
     */
    Variant<SerializedGameState, RequestError> bidForCurrentPowerPlant(int playerId, int bid);

    /**
     * Stops bidding for the current plant.
     *
     * @param playerId
     *            the 0-based id of the player leaving the bidding
     *
     * @return the new game state, or an error if the action is not allowed
     */
    Variant<SerializedGameState, RequestError> doNotBidForCurrentPowerPlant(int playerId);

    /**
     * Removes an over-limit plant and discards the named resource tokens.
     *
     * @param playerId
     *            the 0-based id of the removing player
     * @param powerPlantNumber
     *            the plant to remove
     * @param removedResources
     *            encoded resource tokens to discard
     *
     * @return the new game state, or an error if the removal is not allowed
     */
    Variant<SerializedGameState, RequestError> removePowerPlant(int playerId, int powerPlantNumber,
            String removedResources);

    /**
     * Buys the encoded resource tokens.
     *
     * @param playerId
     *            the 0-based id of the buying player
     * @param resources
     *            encoded resource tokens to buy
     *
     * @return the new game state, or an error if the purchase is not allowed
     */
    Variant<SerializedGameState, RequestError> buyResources(int playerId, String resources);

    /**
     * Buys houses in the named towns.
     *
     * @param playerId
     *            the 0-based id of the player buying houses
     * @param townNames
     *            towns in which houses should be built; may be empty
     *
     * @return the new game state, or an error if the houses cannot be built
     */
    Variant<SerializedGameState, RequestError> buyHouses(int playerId, List<String> townNames);

    /**
     * Uses the listed plants and burns the encoded resource tokens.
     *
     * @param playerId
     *            the 0-based id of the acting player
     * @param powerPlantNumbers
     *            numbers of the plants to use
     * @param resourcesToBurn
     *            encoded resource tokens to burn
     *
     * @return the new game state, or an error if the plants cannot be used
     */
    Variant<SerializedGameState, RequestError> usePowerPlants(int playerId, List<Integer> powerPlantNumbers,
            String resourcesToBurn);
}
