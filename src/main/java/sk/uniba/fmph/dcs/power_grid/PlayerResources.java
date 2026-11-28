package sk.uniba.fmph.dcs.power_grid;

import java.util.List;
import java.util.Optional;

/**
 * A player's stored resources.
 */
public interface PlayerResources {

    /**
     * Returns the stored resources as a flat list, with one entry per resource unit.
     * <p>
     * {@link PlayerBoardFacadeImpl#state()} converts the list into counts using its static {@code getResourceCounts}
     * helper. Implementations must return an unmodifiable list so that callers cannot mutate the player's storage.
     * </p>
     *
     * @return an unmodifiable list of stored resources
     */
    List<Resource> getResources();

    Optional<RequestError> removePowerPlant(PowerPlantNumber ppn, List<Resource> removedResources);

    int numberOfConnectableCities();

    Optional<RequestError> buyResources(List<Resource> resources);

    Variant<Integer, RequestError> usePowerPlant(List<PowerPlantNumber> ppns, List<Resource> resourcesToBurn);
}
