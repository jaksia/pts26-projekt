package sk.uniba.fmph.dcs.power_grid;

import java.util.List;

/**
 * The common supply of resources.
 */
public interface ResourcePool extends InterfaceResourcePoolResourceMarket {

    void putResources(List<Resource> resources);

    /**
     * Serializes this pool as a JSON object fragment.
     *
     * @return the same raw JSON object fragment as {@link #getStateString()}
     */
    @Override
    String toString();
}
