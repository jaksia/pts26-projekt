package sk.uniba.fmph.dcs.power_grid;

import java.util.Comparator;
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
    private final Towns towns;

    /**
     * Creates a facade over the supplied player components.
     *
     * @param money
     *            the player's money
     * @param plants
     *            the player's power plants
     * @param resources
     *            the player's stored resources
     * @param towns
     *            the map component that owns the player's built houses
     *
     * @throws NullPointerException
     *             if any collaborator is {@code null}
     */
    public PlayerBoardFacadeImpl(final PlayerMoney money, final PlayerPowerPlants plants,
            final PlayerResources resources, final Towns towns) {
        Objects.requireNonNull(money, "money can not be null");
        Objects.requireNonNull(plants, "plants can not be null");
        Objects.requireNonNull(resources, "resources can not be null");
        Objects.requireNonNull(towns, "towns can not be null");

        this.money = money;
        this.plants = plants;
        this.resources = resources;
        this.towns = towns;
    }

    /**
     * Production factory for a player board.
     * <p>
     * The money, plant list and resource inventory are private details of this facade. Setup only supplies shared
     * state; the tests can still inject those details through the constructor above.
     * </p>
     *
     * @param market
     *            shared resource market
     * @param pool
     *            shared resource pool
     * @param towns
     *            shared map component that owns the built houses
     * @param startingMoney
     *            the player's initial Elektro
     *
     * @return a board ready for play
     */
    public static PlayerBoardFacadeImpl create(final ResourceMarket market, final ResourcePool pool, final Towns towns,
            final int startingMoney) {
        final PlayerMoney money = new PlayerMoneyImpl(startingMoney);
        final PlayerPowerPlants plants = new PlayerPowerPlantsImpl(new StoreResourcesImpl(), new UsePowerPlantsImpl(),
                new MaximumNumberOfUsablePowerPlantsImpl());
        final PlayerResources resources = new PlayerResourcesImpl(market, money, plants, pool);
        return new PlayerBoardFacadeImpl(money, plants, resources, towns);
    }

    /**
     * Returns the best (highest) number of a power plant owned by the player
     *
     * @return the highest power plant number owned by the player
     */
    @Override
    public PowerPlantNumber bestPowerPlantNumber() {
        return plants.bestPowerPlantNumber();
    }

    /**
     * Returns the money currently available to the player.
     *
     * @return the available amount of money
     */
    @Override
    public int currentMoney() {
        return money.currentMoney();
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
     * Returns the maximum number of cities the player can power with the currently stored resources.
     *
     * @return the number of suppliable cities
     */
    @Override
    public int numberOfSuppliableCities() {
        return resources.numberOfSuppliableCities();
    }

    /**
     * Tells whether a plant removal must be resolved before this player's auction turn can continue.
     *
     * @return {@code true} if the player holds too many power plants
     */
    @Override
    public boolean isAbovePowerPlantLimit() {
        return plants.isAbovePowerPlantLimit();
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
     * Adds a plant to the board and pays its price.
     *
     * @param plant
     *            the plant taken from the market
     * @param price
     *            the price paid for the plant
     *
     * @return {@code false} if the player is now above the limit; the plant was acquired and paid for, and the removal
     *         must be resolved after the bidding action concludes
     */
    @Override
    public boolean receivePowerPlant(final PowerPlant plant, final int price) {
        Objects.requireNonNull(plant, "plant must not be null");
        if (!money.hasEnoughMoney(price)) {
            throw new IllegalArgumentException("Not enough money for power plant " + plant.number());
        }
        boolean withinLimit = plants.receivePowerPlant(plant);
        spendMoney(price);
        return withinLimit;
    }

    /**
     * Removes a power plant and discards the named resource tokens from the player's inventory.
     *
     * @param ppn
     *            the number of the power plant to remove
     * @param removedResources
     *            the resource tokens trashed together with the power plant
     *
     * @return an error if the plant cannot be removed or the tokens are not stored
     */
    @Override
    public Optional<RequestError> removePowerPlant(final PowerPlantNumber ppn, final List<Resource> removedResources) {
        Objects.requireNonNull(ppn, "ppn must not be null");
        Objects.requireNonNull(removedResources, "removedResources must not be null");
        if (removedResources.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("removedResources must not contain null values");
        }
        // The resource component owns both the inventory and the return of discarded tokens to the pool.
        return resources.removePowerPlant(ppn, removedResources);
    }

    /**
     * Stores resources bought from the market; payment is handled by PlayerResources.
     *
     * @param resources
     *            the resources to store
     *
     * @return an error if the resources do not fit into the player's plants or the player cannot afford the purchase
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
     * Uses power plants in a normal bureaucracy turn and credits the income from supplied towns.
     * <p>
     * A plant set may be able to supply more towns than the player owns. Only the built towns are paid for; surplus
     * electricity is wasted (rulebook p. 6).
     * </p>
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
        Objects.requireNonNull(player, "player must not be null");
        Objects.requireNonNull(ppns, "ppns must not be null");
        if (ppns.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("ppns must not contain null values");
        }
        Objects.requireNonNull(resourcesToBurn, "resourcesToBurn must not be null");
        if (resourcesToBurn.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("resourcesToBurn must not contain null values");
        }
        // Read the built-town count before burning resources so a failed lookup cannot leave the board half-updated.
        final int builtTowns = towns.getNumberOfHouses(player);
        switch (resources.usePowerPlants(ppns, resourcesToBurn)) {
            case Variant.Success<Integer, RequestError> success -> {
                money.receiveMoney(Math.min(success.value(), builtTowns));
                return Optional.empty();
            }
            case Variant.Failure<Integer, RequestError> error -> {
                return Optional.of(error.error());
            }
        }
    }

    /**
     * Serializes this board into a deterministic JSON object fragment.
     * <p>
     * The object contains {@code money}, {@code resources} and {@code powerPlants}. All four resource counts are always
     * present and plant numbers are sorted ascending. Keys are currently emitted in that order, but key order is not
     * part of the JSON contract. The result is a raw fragment, suitable for direct embedding into a larger game state
     * JSON object:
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
        final Map<Resource, Integer> counts = resources.getResources();
        final StringBuilder builder = new StringBuilder("{\"money\":").append(money.currentMoney());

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
}
