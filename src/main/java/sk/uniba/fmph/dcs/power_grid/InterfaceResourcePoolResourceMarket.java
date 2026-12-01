package sk.uniba.fmph.dcs.power_grid;

import java.util.List;

public interface InterfaceResourcePoolResourceMarket {

    boolean canTakeResourcesFromStorageSpace(List<Resource> resources);

    void getFromStorageSpace(List<Resource> resources);

    List<Resource> takeResources(List<Resource> resources);

    /**
     * Serializes the pool into a raw JSON object fragment for direct embedding into the game state, not a quoted
     * string. The populated implementation reports {@code supply} and {@code storage} objects with all four resource
     * counts; a no-op implementation may report an empty object.
     *
     * @return the serialized pool state
     */
    String getStateString();
}
