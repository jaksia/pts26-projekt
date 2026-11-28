package sk.uniba.fmph.dcs.power_grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.Before;
import org.junit.Test;

/** Tests for {@link PlayerResourcesImpl}. */
public class PlayerResourcesImplTest {

    private static final PowerPlantNumber COAL_NUMBER = new PowerPlantNumber(3);
    private static final PowerPlantNumber OIL_NUMBER = new PowerPlantNumber(4);
    private static final int STARTING_MONEY = 100;

    /** A minimal wallet that records spending. */
    private static final class MoneyFake implements PlayerMoney {

        private int balance;

        /**
         * Creates a wallet with the given balance.
         *
         * @param balance
         *            the initial amount of money
         */
        MoneyFake(final int balance) {
            this.balance = balance;
        }

        @Override
        public PlayerColor color() {
            return PlayerColor.RED;
        }

        @Override
        public int currentMoney() {
            return balance;
        }

        @Override
        public boolean hasEnoughMoney(final int amount) {
            return balance >= amount;
        }

        @Override
        public void receiveMoney(final int numberOfTowns) {
            balance += numberOfTowns;
        }

        @Override
        public void spendMoney(final int amount) {
            if (!hasEnoughMoney(amount)) {
                throw new AssertionError("Spent more money than the fake wallet holds");
            }
            balance -= amount;
        }

        @Override
        public int getMoney() {
            return balance;
        }
    }

    /** A pool that never supplies stock and records tokens returned by the player. */
    private static final class PoolFake implements ResourcePool, InterfaceResourcePoolResourceMarket {

        /** Snapshots of each call to {@link #putResources(List)}. */
        private final List<List<Resource>> returnedTokens = new ArrayList<>();

        @Override
        public boolean canTakeResourcesFromStorageSpace(final List<Resource> resources) {
            return false;
        }

        @Override
        public void getFromStorageSpace(final List<Resource> resources) {
            throw new AssertionError("Unexpected use of pool storage");
        }

        @Override
        public List<Resource> takeResources(final List<Resource> resources) {
            return List.of();
        }

        @Override
        public void putResources(final List<Resource> resources) {
            returnedTokens.add(List.copyOf(resources));
        }

        @Override
        public String getStateString() {
            return "\"pool\"";
        }

        @Override
        public String toString() {
            return getStateString();
        }
    }

    private MoneyFake money;
    private PoolFake pool;
    private ResourceMarket market;
    private PlayerPowerPlantsImpl plants;
    private PlayerResourcesImpl player;

    /** Builds a player with a coal plant, an oil plant, and a market stocked with both fuels. */
    @Before
    public void setUp() {
        money = new MoneyFake(STARTING_MONEY);
        pool = new PoolFake();
        List<Resource> startingResources = new ArrayList<>(times(Resource.COAL, 4));
        startingResources.addAll(times(Resource.OIL, 4));
        market = new ResourceMarket(pool, startingResources, refillingPattern());
        plants = new PlayerPowerPlantsImpl(new StoreResourcesImpl(), new UsePowerPlantsImpl(),
                new MaximumNumberOfUsablePowerPlantsImpl());
        plants.receivePowerPlant(coalPlant());
        plants.receivePowerPlant(oilPlant());
        player = new PlayerResourcesImpl(market, money, plants, pool);
    }

    /**
     * Creates a coal plant that supplies two cities.
     *
     * @return the plant
     */
    private static PowerPlant coalPlant() {
        return new PowerPlant(COAL_NUMBER, List.of(Resource.COAL), 1, 2);
    }

    /**
     * Creates an oil plant that supplies three cities.
     *
     * @return the plant
     */
    private static PowerPlant oilPlant() {
        return new PowerPlant(OIL_NUMBER, List.of(Resource.OIL), 1, 3);
    }

    /**
     * Builds a refilling pattern that requests no resources; these tests do not refill.
     *
     * @return a pattern valid for all three steps
     */
    private static Map<Integer, Map<Resource, Integer>> refillingPattern() {
        Map<Resource, Integer> empty = new EnumMap<>(Resource.class);
        for (Resource resource : Resource.values()) {
            empty.put(resource, 0);
        }
        return Map.of(1, empty, 2, empty, 3, empty);
    }

    /**
     * Repeats one resource token.
     *
     * @param resource
     *            the resource to repeat
     * @param count
     *            the number of tokens
     *
     * @return the tokens
     */
    private static List<Resource> times(final Resource resource, final int count) {
        List<Resource> tokens = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            tokens.add(resource);
        }
        return tokens;
    }

    /**
     * Reads the complete list of owned plants, so tests can compare before and after states.
     *
     * @param owner
     *            the player whose plants are inspected
     *
     * @return a snapshot of the owned plants
     */
    private static List<PowerPlant> powerPlantsOf(final PlayerPowerPlantsImpl owner) {
        try {
            Field field = PlayerPowerPlantsImpl.class.getDeclaredField("powerPlants");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<PowerPlant> owned = (List<PowerPlant>) field.get(owner);
            return List.copyOf(owned);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot read the owned power plants", e);
        }
    }

    /**
     * Checks that exactly one return-to-pool call happened with the expected tokens.
     *
     * @param expected
     *            the tokens expected in that call
     */
    private void assertReturnedTokens(final Resource... expected) {
        assertEquals(1, pool.returnedTokens.size());
        assertEquals(List.of(expected), pool.returnedTokens.get(0));
    }

    /** Checks that no tokens were returned to the pool. */
    private void assertNoReturnedTokens() {
        assertTrue(pool.returnedTokens.isEmpty());
    }

    /** Exposed resource counts are an unmodifiable snapshot of the inventory. */
    @Test
    public void getResourcesReturnsUnmodifiableSnapshotOfCounts() {
        assertTrue(player.buyResources(List.of(Resource.COAL, Resource.OIL)).isEmpty());

        Map<Resource, Integer> snapshot = player.getResources();
        assertEquals(Map.of(Resource.COAL, 1, Resource.OIL, 1), snapshot);
        assertThrows(UnsupportedOperationException.class, snapshot::clear);

        assertTrue(player.usePowerPlants(List.of(COAL_NUMBER), List.of(Resource.COAL)) instanceof Variant.Success);
        assertEquals(Map.of(Resource.COAL, 1, Resource.OIL, 1), snapshot);
        assertEquals(Map.of(Resource.OIL, 1), player.getResources());
    }

    /** A successful purchase spends the quoted price, removes stock, and adds inventory. */
    @Test
    public void buyResourcesDeductsPriceAndStoresTokens() {
        assertEquals(Integer.valueOf(7), market.getPrice(List.of(Resource.COAL)));

        assertTrue(player.buyResources(List.of(Resource.COAL)).isEmpty());
        assertEquals(STARTING_MONEY - 7, money.balance);
        // One fewer coal moves the next token up from price 7 to price 8.
        assertEquals(Integer.valueOf(8), market.getPrice(List.of(Resource.COAL)));
        assertEquals(2, player.numberOfSuppliableCities());
        assertNoReturnedTokens();
    }

    /** An unavailable purchase changes neither the wallet nor the inventory. */
    @Test
    public void buyResourcesRejectsUnavailableResources() {
        Optional<RequestError> result = player.buyResources(List.of(Resource.GARBAGE));

        assertTrue(result.isPresent());
        assertEquals(STARTING_MONEY, money.balance);
        assertNull(market.getPrice(List.of(Resource.GARBAGE)));
        assertEquals(0, player.numberOfSuppliableCities());
        assertNoReturnedTokens();
    }

    /** An unaffordable purchase leaves the market stock untouched. */
    @Test
    public void buyResourcesRejectsInsufficientMoney() {
        money.balance = 6;

        assertTrue(player.buyResources(List.of(Resource.COAL)).isPresent());
        assertEquals(6, money.balance);
        assertEquals(Integer.valueOf(7), market.getPrice(List.of(Resource.COAL)));
        assertNoReturnedTokens();
    }

    /** A purchase that cannot be stored is rejected before any money is spent. */
    @Test
    public void buyResourcesRejectsResourcesThatDoNotFit() {
        assertTrue(player.buyResources(times(Resource.COAL, 3)).isPresent());

        assertEquals(STARTING_MONEY, money.balance);
        assertEquals(Integer.valueOf(7), market.getPrice(List.of(Resource.COAL)));
        assertEquals(0, player.numberOfSuppliableCities());
        assertNoReturnedTokens();
    }

    /** An exact burn succeeds and removes only the burned tokens. */
    @Test
    public void usePowerPlantsBurnsExactStoredResources() {
        assertTrue(player.buyResources(List.of(Resource.COAL, Resource.OIL)).isEmpty());
        assertEquals(5, player.numberOfSuppliableCities());
        assertNoReturnedTokens();

        Variant<Integer, RequestError> result = player.usePowerPlants(List.of(COAL_NUMBER, OIL_NUMBER),
                List.of(Resource.COAL, Resource.OIL));
        assertTrue(result instanceof Variant.Success);
        assertEquals(Integer.valueOf(5), ((Variant.Success<?, ?>) result).value());
        assertEquals(0, player.numberOfSuppliableCities());
        assertReturnedTokens(Resource.COAL, Resource.OIL);
    }

    /** Missing tokens and a surplus burn are both rejected without consuming anything. */
    @Test
    public void usePowerPlantsLeavesResourcesOnFailure() {
        assertTrue(player.buyResources(times(Resource.COAL, 2)).isEmpty());

        Variant<Integer, RequestError> surplus = player.usePowerPlants(List.of(COAL_NUMBER),
                List.of(Resource.COAL, Resource.COAL));
        assertTrue(surplus instanceof Variant.Failure);
        assertEquals(2, player.numberOfSuppliableCities());

        Variant<Integer, RequestError> missing = player.usePowerPlants(List.of(COAL_NUMBER), List.of(Resource.OIL));
        assertTrue(missing instanceof Variant.Failure);
        assertEquals(2, player.numberOfSuppliableCities());
        assertNoReturnedTokens();
    }

    /** Removing a plant discards the named tokens and keeps the survivors. */
    @Test
    public void removePowerPlantDiscardsSpecifiedResources() {
        assertTrue(player.buyResources(List.of(Resource.COAL, Resource.OIL)).isEmpty());
        assertNoReturnedTokens();
        List<PowerPlant> before = powerPlantsOf(plants);
        assertEquals(List.of(coalPlant(), oilPlant()), before);

        assertTrue(player.removePowerPlant(COAL_NUMBER, List.of(Resource.COAL)).isEmpty());
        List<PowerPlant> expected = new ArrayList<>(before);
        expected.removeIf(plant -> plant.number().equals(COAL_NUMBER));
        assertEquals(expected, powerPlantsOf(plants));
        assertEquals(3, player.numberOfSuppliableCities());
        assertReturnedTokens(Resource.COAL);
    }

    /** Bad removals leave both the plant list and the inventory unchanged. */
    @Test
    public void removePowerPlantRejectsInvalidRequestsWithoutStateChange() {
        assertTrue(player.buyResources(List.of(Resource.COAL, Resource.COAL, Resource.OIL, Resource.OIL)).isEmpty());
        assertEquals(5, player.numberOfSuppliableCities());
        List<PowerPlant> before = powerPlantsOf(plants);

        assertTrue(player.removePowerPlant(COAL_NUMBER, List.of()).isPresent());
        assertEquals(before, powerPlantsOf(plants));
        assertEquals(5, player.numberOfSuppliableCities());

        assertTrue(player.removePowerPlant(new PowerPlantNumber(5), List.of()).isPresent());
        assertEquals(before, powerPlantsOf(plants));

        assertTrue(player.removePowerPlant(COAL_NUMBER, times(Resource.COAL, 3)).isPresent());
        assertEquals(before, powerPlantsOf(plants));
        assertEquals(5, player.numberOfSuppliableCities());
        assertNoReturnedTokens();
    }

    /** Missing collaborators are rejected at construction time. */
    @Test
    public void constructorRejectsNullDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new PlayerResourcesImpl(null, money, plants, pool));
        assertThrows(IllegalArgumentException.class, () -> new PlayerResourcesImpl(market, null, plants, pool));
        assertThrows(IllegalArgumentException.class, () -> new PlayerResourcesImpl(market, money, null, pool));
        assertThrows(IllegalArgumentException.class, () -> new PlayerResourcesImpl(market, money, plants, null));
    }
}
