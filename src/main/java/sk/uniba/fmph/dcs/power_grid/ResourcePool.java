package sk.uniba.fmph.dcs.power_grid;

import java.util.List;

/**
 * The common supply of resources.
 */
public interface ResourcePool extends InterfaceResourcePoolResourceMarket {

    void putResources(List<Resource> resources);

    @Override
    String toString();
}
