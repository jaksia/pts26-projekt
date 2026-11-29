package sk.uniba.fmph.dcs.power_grid;

import java.util.List;

/**
 * Minimal stand-in for the common resource pool.
 * <p>
 * It intentionally holds no tokens: discarded resources are dropped and refills request none from storage. This keeps
 * the controller constructible until a real pool implementation is wired in.
 * </p>
 */
public final class PlaceholderResourcePool implements ResourcePool, InterfaceResourcePoolResourceMarket {

    @Override
    public boolean canTakeResourcesFromStorageSpace(final List<Resource> resources) {
        return false;
    }

    @Override
    public void getFromStorageSpace(final List<Resource> resources) {
        // No-op placeholder.
    }

    @Override
    public List<Resource> takeResources(final List<Resource> resources) {
        return List.of();
    }

    @Override
    public void putResources(final List<Resource> resources) {
        // No-op placeholder.
    }

    @Override
    public String getStateString() {
        return "{}";
    }

    @Override
    public String toString() {
        return getStateString();
    }
}
