package sk.uniba.fmph.dcs.power_grid;

import java.util.List;
import java.util.Optional;

/**
 * Facade over a player's money, power plants and resources.
 */
public interface PlayerBoardFacade {

    PowerPlantNumber bestPowerPlantNumber();

    int currentMoney();

    void spendMoney(int amount);

    int numberOfSuppliableCities();

    /**
     * Tells whether the player currently holds more plants than the limit allows.
     * <p>
     * The controller consults this for the acting player after each completed atomic bidding action. A {@code true}
     * result must be resolved by {@link #removePowerPlant(PowerPlantNumber, List)} before further auction actions or
     * the next phase are processed.
     * </p>
     *
     * @return {@code true} if a plant removal must be resolved
     */
    boolean isAbovePowerPlantLimit();

    boolean hasEnoughMoney(int amount);

    /**
     * @param plant
     *            the power plant to receive, as taken from the market
     * @param price
     *            the price paid for the power plant
     *
     * @return {@code false} if the player is above the power plant limit after receiving the plant; the price is paid
     *         either way and the over-limit state must be resolved after the bidding action concludes
     */
    boolean receivePowerPlant(PowerPlant plant, int price);

    /**
     * Removes a power plant and discards the named resource tokens from the player's inventory.
     *
     * @param ppn
     *            the number of the power plant to remove, which may not be the most recently received plant
     * @param removedResources
     *            the resource tokens trashed together with the power plant
     *
     * @return an error if the plant cannot be removed or the tokens are not stored
     */
    Optional<RequestError> removePowerPlant(PowerPlantNumber ppn, List<Resource> removedResources);

    Optional<RequestError> buyResources(List<Resource> resources);

    Optional<RequestError> usePowerPlants(PlayerColor player, List<PowerPlantNumber> ppns,
            List<Resource> resourcesToBurn);

    /**
     * Serializes the player board into a JSON object fragment.
     * <p>
     * The object contains {@code money}, {@code resources} and {@code powerPlants}; the resource object always contains
     * all four resource types, and plant numbers are sorted ascending. Keys are currently emitted in that order, but
     * key order is not part of the JSON contract. The result is a raw JSON fragment meant to be embedded directly into
     * a larger serialized game state, not quoted as a string.
     * </p>
     *
     * @return the serialized state of this player board
     */
    String state();
}
