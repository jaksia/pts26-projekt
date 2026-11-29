package sk.uniba.fmph.dcs.power_grid;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A player's power plants.
 */
public interface PlayerPowerPlants {

    /**
     * Returns the player's highest-numbered power plant.
     *
     * @return the highest power plant number
     */
    PowerPlantNumber bestPowerPlantNumber();

    /**
     * Returns the numbers of all owned power plants.
     * <p>
     * Implementations need not keep a particular order; {@link PlayerBoardFacadeImpl#state()} sorts the numbers when
     * producing its JSON fragment.
     * </p>
     *
     * @return an immutable list of owned power plant numbers
     */
    List<PowerPlantNumber> ownedPowerPlantNumbers();

    /**
     * Adds a power plant to the player's collection.
     * <p>
     * The plant is always accepted. A {@code false} return means the player now holds too many plants; after the
     * bidding action concludes, the controller must require {@link #removePowerPlant(PowerPlantNumber, Map)} from this
     * player, choosing a plant other than the one just received, before the auction can continue.
     * </p>
     *
     * @param pp
     *            the power plant to receive
     *
     * @return {@code false} if the player is above the power plant limit after adding the plant
     */
    boolean receivePowerPlant(PowerPlant pp);

    /**
     * Tells whether the player currently holds more plants than the limit allows.
     *
     * @return {@code true} if a plant removal must be resolved before the auction can continue
     */
    boolean isAbovePowerPlantLimit();

    /**
     * Removes a power plant after checking that the surviving resources fit into the remaining plants.
     *
     * @param ppn
     *            the power plant to remove; it may not be the most recently received plant
     * @param newResources
     *            counts of the resources that survive the trashing
     *
     * @return an error if the plant is not owned, is the newest plant, or the resources do not fit
     */
    Optional<RequestError> removePowerPlant(PowerPlantNumber ppn, Map<Resource, Integer> newResources);

    /**
     * Calculates the largest number of cities the player can supply.
     *
     * @param resources
     *            counts of each available resource type
     *
     * @return the maximum number of suppliable cities
     */
    int numberOfSuppliableCities(Map<Resource, Integer> resources);

    /**
     * Checks whether the given resource counts fit into the player's plants.
     *
     * @param resources
     *            counts of each resource type
     *
     * @return {@code true} if every resource can be stored
     */
    boolean canStoreResources(Map<Resource, Integer> resources);

    /**
     * Calculates the cities supplied by an exact selection of the player's plants and resources.
     *
     * @param ppns
     *            the selected power plant numbers
     * @param resourcesToBurn
     *            counts of each resource type to burn
     *
     * @return the number of supplied cities, or an error for an invalid selection
     */
    Variant<Integer, RequestError> usePowerPlants(List<PowerPlantNumber> ppns, Map<Resource, Integer> resourcesToBurn);
}
