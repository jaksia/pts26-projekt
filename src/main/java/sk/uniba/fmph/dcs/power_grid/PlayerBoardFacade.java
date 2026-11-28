package sk.uniba.fmph.dcs.power_grid;

import java.util.List;
import java.util.Optional;

/**
 * Facade over a player's money, power plants and resources.
 */
public interface PlayerBoardFacade {

    PowerPlantNumber bestPowerPlantNumber();

    int outstandingMoney();

    void spendMoney(int amount);

    int numberOfConnectableCities();

    boolean hasEnoughMoney(int amount);

    /**
     * @param plant
     *            the power plant to receive, as taken from the market
     * @param price
     *            the price paid for the power plant
     *
     * @return {@code false} if the player is above the power plant limit; in that case no money is spent
     */
    boolean receivePowerPlant(PowerPlant plant, int price);

    /**
     * Removes a power plant by number and forwards the counts of resources discarded with it.
     *
     * @param ppn
     *            the number of the power plant to remove
     * @param removedResources
     *            the resources trashed together with the power plant
     *
     * @return an error if the power plant cannot be removed
     */
    Optional<RequestError> removePowerPlant(PowerPlantNumber ppn, List<Resource> removedResources);

    Optional<RequestError> buyResources(List<Resource> resources);

    Optional<RequestError> usePowerPlants(PlayerColor player, List<PowerPlantNumber> ppns,
            List<Resource> resourcesToBurn);

    /**
     * Uses power plants in the final bureaucracy phase. The selected plants still burn their resources, but the player
     * earns no money for the supplied cities.
     *
     * @param player
     *            the player using the power plants
     * @param ppns
     *            the selected power plant numbers
     * @param resourcesToBurn
     *            the resources to burn
     *
     * @return an error if the selection or resources are invalid
     */
    Optional<RequestError> usePowerPlantsForFinalScoring(PlayerColor player, List<PowerPlantNumber> ppns,
            List<Resource> resourcesToBurn);

    /**
     * Serializes the player board into a JSON object fragment.
     * <p>
     * Keys are emitted in a fixed order: {@code money}, {@code resources}, {@code powerPlants}. The resource object
     * always contains all four resource types, and plant numbers are sorted ascending. The result is a raw JSON
     * fragment meant to be embedded directly into a larger serialized game state, not quoted as a string.
     * </p>
     *
     * @return the serialized state of this player board
     */
    String state();
}
