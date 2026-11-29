package sk.uniba.fmph.dcs.power_grid;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A player's resource inventory, coordinating purchases with the market and the player's money.
 */
public final class PlayerResourcesImpl implements PlayerResources {

    private final ResourceMarket market;
    private final PlayerMoney money;
    private final PlayerPowerPlants powerPlants;
    private final ResourcePool pool;
    private final Map<Resource, Integer> resources = new EnumMap<>(Resource.class);

    /**
     * Creates an empty inventory backed by the given collaborators.
     *
     * @param market
     *            the market that quotes and sells resource tokens
     * @param money
     *            the player's wallet, used to pay for purchases
     * @param powerPlants
     *            the player's plants, which define storage capacity and fuel rules
     * @param pool
     *            the common pool that receives discarded or burned tokens
     *
     * @throws IllegalArgumentException
     *             if any dependency is {@code null}
     */
    public PlayerResourcesImpl(final ResourceMarket market, final PlayerMoney money,
            final PlayerPowerPlants powerPlants, final ResourcePool pool) {
        if (market == null || money == null || powerPlants == null || pool == null) {
            throw new IllegalArgumentException("Dependencies may not be null");
        }
        this.market = market;
        this.money = money;
        this.powerPlants = powerPlants;
        this.pool = pool;
    }

    @Override
    public Optional<RequestError> removePowerPlant(final PowerPlantNumber ppn, final List<Resource> removedResources) {
        Map<Resource, Integer> discarded = count(removedResources);
        Optional<RequestError> unavailable = checkStored(discarded);
        if (unavailable.isPresent()) {
            return unavailable;
        }
        Map<Resource, Integer> surviving = subtract(resources, discarded);
        // surviving is the post-trash inventory; commit it only if the plant can be removed.
        Optional<RequestError> result = powerPlants.removePowerPlant(ppn, surviving);
        if (result.isEmpty()) {
            returnToPool(removedResources);
            resources.clear();
            resources.putAll(surviving);
        }
        return result;
    }

    @Override
    public Map<Resource, Integer> getResources() {
        return Map.copyOf(resources);
    }

    @Override
    public int numberOfSuppliableCities() {
        // The delegate reads the counts only; PlayerResources keeps ownership of the map.
        return powerPlants.numberOfSuppliableCities(resources);
    }

    @Override
    public Optional<RequestError> buyResources(final List<Resource> requested) {
        Map<Resource, Integer> requestedCounts = count(requested);
        Map<Resource, Integer> afterPurchase = addCounts(resources, requestedCounts);
        // Validate capacity before touching money, price, or market state.
        if (!powerPlants.canStoreResources(afterPurchase)) {
            return Optional.of(new RequestError("Resources do not fit into the player's power plants."));
        }
        Optional<Integer> price = market.getPrice(requested);
        if (price.isEmpty()) {
            return Optional.of(new RequestError("Resources are not available in the market or storage."));
        }
        if (!money.hasEnoughMoney(price.get())) {
            return Optional.of(new RequestError("Not enough money to buy resources: " + price.get()));
        }
        money.spendMoney(price.get());
        market.takeResources(requested);
        resources.clear();
        resources.putAll(afterPurchase);
        return Optional.empty();
    }

    @Override
    public Variant<Integer, RequestError> usePowerPlants(final List<PowerPlantNumber> ppns,
            final List<Resource> resourcesToBurn) {
        Map<Resource, Integer> toBurn = count(resourcesToBurn);
        Optional<RequestError> unavailable = checkStored(toBurn);
        if (unavailable.isPresent()) {
            return Variant.failure(unavailable.get());
        }
        // The delegate receives exact counts, never the player's mutable inventory.
        Variant<Integer, RequestError> result = powerPlants.usePowerPlants(ppns, toBurn);
        if (result instanceof Variant.Success<?, ?>) {
            returnToPool(resourcesToBurn);
            Map<Resource, Integer> afterBurn = subtract(resources, toBurn);
            resources.clear();
            resources.putAll(afterBurn);
        }
        return result;
    }

    /**
     * Returns tokens to the common pool after a successful operation removes them.
     *
     * @param tokens
     *            the discarded or burned tokens; an empty list is ignored
     */
    private void returnToPool(final List<Resource> tokens) {
        if (!tokens.isEmpty()) {
            pool.putResources(tokens);
        }
    }

    /**
     * Counts resource tokens into a map.
     *
     * @param tokens
     *            the tokens to count
     *
     * @return counts by resource type
     *
     * @throws IllegalArgumentException
     *             if {@code tokens} is {@code null} or contains {@code null}
     */
    private static Map<Resource, Integer> count(final List<Resource> tokens) {
        if (tokens == null) {
            throw new IllegalArgumentException("Resource list may not be null");
        }
        Map<Resource, Integer> counts = new EnumMap<>(Resource.class);
        for (Resource resource : tokens) {
            if (resource == null) {
                throw new IllegalArgumentException("Resource list may not contain null");
            }
            counts.merge(resource, 1, Integer::sum);
        }
        return counts;
    }

    /**
     * Adds resource counts to the stored counts without changing either input.
     *
     * @param stored
     *            the current inventory counts
     * @param added
     *            counts to add
     *
     * @return the combined counts
     */
    private static Map<Resource, Integer> addCounts(final Map<Resource, Integer> stored,
            final Map<Resource, Integer> added) {
        Map<Resource, Integer> combined = new EnumMap<>(Resource.class);
        combined.putAll(stored);
        for (Map.Entry<Resource, Integer> entry : added.entrySet()) {
            combined.merge(entry.getKey(), entry.getValue(), Integer::sum);
        }
        return combined;
    }

    /**
     * Removes counted tokens from a copy of the inventory.
     *
     * @param stored
     *            the current inventory counts
     * @param removed
     *            counts that are known to be available in {@code stored}
     *
     * @return a copy of {@code stored} with the tokens removed
     */
    private static Map<Resource, Integer> subtract(final Map<Resource, Integer> stored,
            final Map<Resource, Integer> removed) {
        Map<Resource, Integer> remaining = new EnumMap<>(Resource.class);
        remaining.putAll(stored);
        for (Map.Entry<Resource, Integer> entry : removed.entrySet()) {
            int left = remaining.getOrDefault(entry.getKey(), 0) - entry.getValue();
            if (left == 0) {
                remaining.remove(entry.getKey());
            } else {
                remaining.put(entry.getKey(), left);
            }
        }
        return remaining;
    }

    /**
     * Checks that the inventory can supply the requested counts.
     *
     * @param requested
     *            counts of tokens the player wants to discard or burn
     *
     * @return an error describing the first missing resource type, or empty if all are stored
     */
    private Optional<RequestError> checkStored(final Map<Resource, Integer> requested) {
        for (Map.Entry<Resource, Integer> entry : requested.entrySet()) {
            int available = resources.getOrDefault(entry.getKey(), 0);
            if (entry.getValue() > available) {
                return Optional.of(new RequestError("Not enough stored " + entry.getKey() + ": requested "
                        + entry.getValue() + ", have " + available));
            }
        }
        return Optional.empty();
    }
}
