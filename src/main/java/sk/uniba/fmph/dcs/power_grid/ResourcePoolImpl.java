package sk.uniba.fmph.dcs.power_grid;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Default implementation of the common resource supply.
 * <p>
 * The 84 resource tokens (24 coal, 24 oil, 24 garbage, 12 uranium — rulebook p. 2) are split between the {@code supply}
 * next to the market and, on the USA map only, the dedicated coal storage space (p. 3). The {@code usa} flag routes
 * coal returns and refill requests to that storage; every other resource always uses the common supply. The storage
 * starts empty and is never used on Germany.
 * </p>
 * <p>
 * {@link #takeResources(List)} removes only the tokens the relevant source can provide and returns them (partial
 * resupply is expected when resources are hoarded on plants — rulebook p. 7). {@link #putResources(List)} returns
 * tokens to the supply or, on USA, to the coal storage, never to the market (rulebook pp. 5–7).
 * {@link #getFromStorageSpace(List)} is the green interface's storage abstraction for the USA coal purchase path
 * (rulebook p. 5).
 * </p>
 */
public final class ResourcePoolImpl implements ResourcePool {

    // Physical token counts (rulebook p. 2). They coincide with ResourceMarket.MAX_RESOURCES (market slot counts) by
    // value only; keep the two independent.
    private static final Map<Resource, Integer> TOTAL_TOKENS = Map.of(Resource.COAL, 24, Resource.OIL, 24,
            Resource.GARBAGE, 24, Resource.URANIUM, 12);

    private final EnumMap<Resource, Integer> supply;
    private final EnumMap<Resource, Integer> storage;
    private final boolean usa;

    /**
     * Creates a Germany-style pool with no USA coal storage.
     *
     * @param supply
     *            the tokens in the common supply
     */
    public ResourcePoolImpl(final Map<Resource, Integer> supply) {
        this(supply, false);
    }

    /**
     * Creates a pool for the selected map.
     *
     * @param supply
     *            the tokens in the common supply
     * @param usa
     *            whether coal uses the dedicated USA storage space
     */
    public ResourcePoolImpl(final Map<Resource, Integer> supply, final boolean usa) {
        requireCounts(supply, "supply");
        this.supply = copy(supply);
        this.storage = copy(Map.of());
        this.usa = usa;
        if (usa && this.supply.get(Resource.COAL) != 0) {
            throw new IllegalArgumentException("USA coal supply must start empty; all coal tokens start on the market");
        }
        requireTotals(this.supply, this.storage);
    }

    @Override
    public boolean canTakeResourcesFromStorageSpace(final List<Resource> resources) {
        requireResources(resources, "resources");
        if (!usa) {
            return false;
        }
        Map<Resource, Integer> requested = count(resources);
        for (Map.Entry<Resource, Integer> entry : requested.entrySet()) {
            if (entry.getKey() != Resource.COAL || storage.get(entry.getKey()) < entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void getFromStorageSpace(final List<Resource> resources) {
        if (!canTakeResourcesFromStorageSpace(resources)) {
            throw new IllegalArgumentException("Storage does not contain the requested resources");
        }
        for (Resource resource : resources) {
            storage.put(resource, storage.get(resource) - 1);
        }
    }

    @Override
    public List<Resource> takeResources(final List<Resource> resources) {
        requireResources(resources, "resources");
        List<Resource> taken = new ArrayList<>();
        for (Resource resource : resources) {
            EnumMap<Resource, Integer> source = usesCoalStorage(resource) ? storage : supply;
            int available = source.get(resource);
            if (available > 0) {
                source.put(resource, available - 1);
                taken.add(resource);
            }
        }
        return taken;
    }

    @Override
    public void putResources(final List<Resource> resources) {
        requireResources(resources, "resources");
        Map<Resource, Integer> requested = count(resources);
        for (Map.Entry<Resource, Integer> entry : requested.entrySet()) {
            Resource resource = entry.getKey();
            long total = (long) supply.get(resource) + storage.get(resource) + entry.getValue();
            if (total > TOTAL_TOKENS.get(resource)) {
                throw new IllegalArgumentException("Too many " + resource + " tokens");
            }
        }
        for (Resource resource : resources) {
            EnumMap<Resource, Integer> destination = usesCoalStorage(resource) ? storage : supply;
            destination.put(resource, destination.get(resource) + 1);
        }
    }

    /**
     * Tells whether a resource uses the USA coal storage instead of the common supply.
     *
     * @param resource
     *            the resource to route
     *
     * @return {@code true} for coal on the USA map
     */
    private boolean usesCoalStorage(final Resource resource) {
        return usa && resource == Resource.COAL;
    }

    @Override
    public String getStateString() {
        StringBuilder state = new StringBuilder();
        state.append("{\"supply\":");
        appendCounts(state, supply);
        state.append(",\"storage\":");
        appendCounts(state, storage);
        state.append('}');
        return state.toString();
    }

    @Override
    public String toString() {
        return getStateString();
    }

    private static void appendCounts(final StringBuilder target, final Map<Resource, Integer> counts) {
        target.append('{');
        boolean first = true;
        for (Resource resource : Resource.values()) {
            if (!first) {
                target.append(',');
            }
            first = false;
            target.append('"').append(resource.name().toLowerCase(Locale.ROOT)).append("\":")
                    .append(counts.get(resource));
        }
        target.append('}');
    }

    private static EnumMap<Resource, Integer> count(final List<Resource> resources) {
        EnumMap<Resource, Integer> counts = new EnumMap<>(Resource.class);
        for (Resource resource : resources) {
            counts.merge(resource, 1, Integer::sum);
        }
        return counts;
    }

    private static void requireResources(final List<Resource> resources, final String name) {
        if (resources == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        for (Resource resource : resources) {
            if (resource == null) {
                throw new IllegalArgumentException(name + " contains a null resource");
            }
        }
    }

    private static void requireCounts(final Map<Resource, Integer> counts, final String name) {
        if (counts == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        for (Map.Entry<Resource, Integer> entry : counts.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue() < 0) {
                throw new IllegalArgumentException(name + " contains an invalid count");
            }
        }
    }

    private static void requireTotals(final Map<Resource, Integer> supply, final Map<Resource, Integer> storage) {
        for (Resource resource : Resource.values()) {
            long total = (long) supply.getOrDefault(resource, 0) + storage.getOrDefault(resource, 0);
            if (total > TOTAL_TOKENS.get(resource)) {
                throw new IllegalArgumentException("Too many " + resource + " tokens");
            }
        }
    }

    private static EnumMap<Resource, Integer> copy(final Map<Resource, Integer> counts) {
        EnumMap<Resource, Integer> result = new EnumMap<>(Resource.class);
        for (Resource resource : Resource.values()) {
            result.put(resource, counts.getOrDefault(resource, 0));
        }
        return result;
    }
}
