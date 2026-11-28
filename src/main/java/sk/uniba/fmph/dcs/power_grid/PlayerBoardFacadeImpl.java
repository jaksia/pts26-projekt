package sk.uniba.fmph.dcs.power_grid;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Default {@link PlayerBoardFacade} implementation.
 * <p>
 * The facade holds no game state of its own. It delegates money, power plant and resource operations to the injected
 * collaborators and guarantees that {@link #state()} emits a stable, parseable JSON fragment.
 * </p>
 */
public final class PlayerBoardFacadeImpl implements PlayerBoardFacade {
    private final PlayerMoney money;
    private final PlayerPowerPlants plants;
    private final PlayerResources resources;

    /**
     * Creates a facade over the supplied player components.
     *
     * @param money
     *            the player's money
     * @param plants
     *            the player's power plants
     * @param resources
     *            the player's stored resources
     *
     * @throws NullPointerException
     *             if any collaborator is {@code null}
     */
    public PlayerBoardFacadeImpl(final PlayerMoney money, final PlayerPowerPlants plants,
            final PlayerResources resources) {
        Objects.requireNonNull(money, "money can not be null");
        Objects.requireNonNull(plants, "plants can not be null");
        Objects.requireNonNull(resources, "resources can not be null");

        this.money = money;
        this.plants = plants;
        this.resources = resources;
    }

    /**
     * Returns the player's highest-numbered power plant.
     *
     * @return the best owned power plant number
     */
    @Override
    public PowerPlantNumber bestPowerPlantNumber() {
        return plants.bestPowerPlant();
    }

    /**
     * Returns the money currently available to the player.
     *
     * @return the unspent amount of money
     */
    @Override
    public int outstandingMoney() {
        return money.getMoney();
    }

    /**
     * Spends the given amount of money.
     *
     * @param amount
     *            the amount to spend
     */
    @Override
    public void spendMoney(final int amount) {
        money.spendMoney(amount);
    }

    /**
     * Returns the number of cities the player can connect with the currently stored resources.
     *
     * @return the number of connectable cities
     */
    @Override
    public int numberOfConnectableCities() {
        return resources.numberOfConnectableCities();
    }

    /**
     * Checks whether the player can afford the given amount.
     *
     * @param amount
     *            the amount to check
     *
     * @return {@code true} if the player has at least that much money
     */
    @Override
    public boolean hasEnoughMoney(final int amount) {
        return money.hasEnoughMoney(amount);
    }

    /**
     * Adds a plant to the board and pays its price only if the plant was accepted.
     *
     * @param plant
     *            the plant taken from the market
     * @param price
     *            the price paid for the plant
     *
     * @return {@code false} if the plant limit was reached; in that case no money is spent
     */
    @Override
    public boolean receivePowerPlant(final PowerPlant plant, final int price) {
        Objects.requireNonNull(plant, "plant must not be null");
        if (!plants.receivePowerPlant(plant)) {
            return false;
        }
        spendMoney(price);
        return true;
    }

    /**
     * Removes a power plant by number and forwards the counts of resources discarded with it.
     *
     * @param ppn
     *            the number of the power plant to remove
     * @param removedResources
     *            the resources trashed together with the power plant
     *
     * @return an error if the power plant cannot be removed
     */
    @Override
    public Optional<RequestError> removePowerPlant(final PowerPlantNumber ppn, final List<Resource> removedResources) {
        Objects.requireNonNull(ppn, "ppn must not be null");
        Objects.requireNonNull(removedResources, "removedResources must not be null");
        if (removedResources.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("removedResources must not contain null values");
        }
        return plants.removePowerPlant(ppn, getResourceCounts(removedResources));
    }

    /**
     * Stores resources bought from the market; payment is handled by the calling phase.
     *
     * @param resources
     *            the resources to store
     *
     * @return an error if the resources do not fit into the player's plants
     */
    @Override
    public Optional<RequestError> buyResources(final List<Resource> resources) {
        Objects.requireNonNull(resources, "resources must not be null");
        if (resources.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("resources must not contain null values");
        }
        return this.resources.buyResources(resources);
    }

    /**
     * Uses power plants in a normal bureaucracy turn and credits the income from supplied cities.
     *
     * @param player
     *            the player using the plants
     * @param ppns
     *            the selected power plant numbers
     * @param resourcesToBurn
     *            the resources to burn
     *
     * @return an error if the selection or resources are invalid
     */
    @Override
    public Optional<RequestError> usePowerPlants(final PlayerColor player, final List<PowerPlantNumber> ppns,
            final List<Resource> resourcesToBurn) {
        validatePowerPlantUse(player, ppns, resourcesToBurn);
        return usePowerPlantsInternal(ppns, resourcesToBurn, true);
    }

    /**
     * Uses power plants in the final bureaucracy turn without crediting income.
     *
     * @param player
     *            the player using the plants
     * @param ppns
     *            the selected power plant numbers
     * @param resourcesToBurn
     *            the resources to burn
     *
     * @return an error if the selection or resources are invalid
     */
    @Override
    public Optional<RequestError> usePowerPlantsForFinalScoring(final PlayerColor player,
            final List<PowerPlantNumber> ppns, final List<Resource> resourcesToBurn) {
        validatePowerPlantUse(player, ppns, resourcesToBurn);
        return usePowerPlantsInternal(ppns, resourcesToBurn, false);
    }

    /**
     * Serializes this board into a deterministic JSON object fragment.
     * <p>
     * The key order is fixed to {@code money}, {@code resources}, {@code powerPlants}. All four resource counts are
     * always present and plant numbers are sorted ascending. The result is a raw fragment, suitable for direct
     * embedding into a larger game state JSON object:
     * </p>
     *
     * <pre>
     * {"money":12,"resources":{"coal":2,"oil":0,"garbage":1,"uranium":0},"powerPlants":[3,7]}
     * </pre>
     *
     * @return the serialized board state
     */
    @Override
    public String state() {
        final Map<Resource, Integer> counts = getResourceCounts(resources.getResources());
        final StringBuilder builder = new StringBuilder("{\"money\":").append(money.getMoney());

        builder.append(",\"resources\":{");
        boolean first = true;
        for (Resource resource : Resource.values()) {
            if (!first) {
                builder.append(',');
            }
            first = false;
            builder.append('"').append(resource.name().toLowerCase(Locale.ROOT)).append("\":")
                    .append(counts.getOrDefault(resource, 0));
        }

        builder.append("},\"powerPlants\":[");
        final List<PowerPlantNumber> numbers = plants.ownedPowerPlantNumbers().stream()
                .sorted(Comparator.comparingInt(PowerPlantNumber::number)).toList();
        for (int i = 0; i < numbers.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(numbers.get(i).number());
        }
        return builder.append("]}").toString();
    }

    /**
     * Runs the shared power-plant usage logic.
     *
     * @param ppns
     *            the selected power plant numbers
     * @param resourcesToBurn
     *            the resources to burn
     * @param paid
     *            whether successful usage should credit income to the player
     *
     * @return an error if the plants cannot be used
     */
    private Optional<RequestError> usePowerPlantsInternal(final List<PowerPlantNumber> ppns,
            final List<Resource> resourcesToBurn, final boolean paid) {
        Variant<Integer, RequestError> result = resources.usePowerPlant(ppns, resourcesToBurn);
        switch (result) {
            case Variant.Success<Integer, RequestError> success -> {
                if (paid) {
                    money.receiveMoney(success.value());
                }
                return Optional.empty();
            }
            case Variant.Failure<Integer, RequestError> failure -> {
                return Optional.of(failure.error());
            }
        }
    }

    /**
     * Validates the arguments shared by normal and final power-plant usage.
     *
     * @param player
     *            the player using the plants
     * @param ppns
     *            the selected power plant numbers
     * @param resourcesToBurn
     *            the resources to burn
     *
     * @throws NullPointerException
     *             if any argument or list element is {@code null}
     */
    private static void validatePowerPlantUse(final PlayerColor player, final List<PowerPlantNumber> ppns,
            final List<Resource> resourcesToBurn) {
        Objects.requireNonNull(player, "player must not be null");
        Objects.requireNonNull(ppns, "ppns must not be null");
        if (ppns.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("ppns must not contain null values");
        }
        Objects.requireNonNull(resourcesToBurn, "resourcesToBurn must not be null");
        if (resourcesToBurn.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("resourcesToBurn must not contain null values");
        }
    }

    /**
     * Converts a flat resource list into counts, used both for plant removal and for state serialization.
     *
     * @param resources
     *            the resources to count
     *
     * @return a map from resource type to the number of occurrences
     */
    private static Map<Resource, Integer> getResourceCounts(final List<Resource> resources) {
        Map<Resource, Integer> map = new HashMap<>();
        for (Resource resource : resources) {
            map.merge(resource, 1, Integer::sum);
        }
        return map;
    }
}
