package sk.uniba.fmph.dcs.power_grid;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A player's stored resources and the purchases that add to them.
 */
public interface PlayerResources {

    /**
     * Returns the stored resources as counts by resource type.
     * <p>
     * {@link PlayerBoardFacadeImpl#state()} reads these counts directly. Implementations must return an unmodifiable
     * map so that callers cannot mutate the player's storage.
     * </p>
     *
     * @return an unmodifiable map from resource type to the number of stored units
     */
    Map<Resource, Integer> getResources();

    /**
     * Removes a power plant after first discarding the given resource tokens, which return to the common pool.
     *
     * @param ppn
     *            the power plant to remove
     * @param removedResources
     *            resource tokens the player discards
     *
     * @return an error if the plant is not owned, the tokens are not stored, or the survivors do not fit
     *
     * @throws IllegalArgumentException
     *             if {@code ppn} or {@code removedResources} is {@code null}, or the list contains {@code null}
     */
    Optional<RequestError> removePowerPlant(PowerPlantNumber ppn, List<Resource> removedResources);

    /**
     * Returns the largest number of cities the stored resources can supply.
     *
     * @return the maximum number of suppliable cities
     */
    int numberOfSuppliableCities();

    /**
     * Buys the requested resource tokens, spending exactly their market price.
     *
     * @param resources
     *            resource tokens to buy
     *
     * @return an error if they do not fit, are unavailable, or are too expensive; empty on success
     *
     * @throws IllegalArgumentException
     *             if {@code resources} is {@code null} or contains {@code null}
     */
    Optional<RequestError> buyResources(List<Resource> resources);

    /**
     * Burns an exact selection of stored resources in the selected power plants, returning them to the common pool.
     *
     * @param ppns
     *            the selected power plant numbers
     * @param resourcesToBurn
     *            stored resource tokens to burn
     *
     * @return the supplied city count, or an error for an invalid selection
     *
     * @throws IllegalArgumentException
     *             if either argument is {@code null} or contains {@code null}
     */
    Variant<Integer, RequestError> usePowerPlants(List<PowerPlantNumber> ppns, List<Resource> resourcesToBurn);
}
