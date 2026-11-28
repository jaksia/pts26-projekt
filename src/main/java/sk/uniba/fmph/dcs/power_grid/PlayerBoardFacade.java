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

    Optional<RequestError> removePowerPlant(PowerPlant plant, List<Resource> removedResources);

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

    String state();
}
