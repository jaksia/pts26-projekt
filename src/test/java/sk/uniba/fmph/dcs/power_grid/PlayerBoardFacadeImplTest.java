package sk.uniba.fmph.dcs.power_grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/**
 * Solitary unit tests for {@link PlayerBoardFacadeImpl}.
 * <p>
 * The injected collaborators are replaced by small fakes so that delegation, payment and state serialization are
 * verified without depending on concrete implementations of {@link PlayerMoney}, {@link PlayerPowerPlants} or
 * {@link PlayerResources}.
 * </p>
 */
public class PlayerBoardFacadeImplTest {

    private static final PowerPlant PLANT = new PowerPlant(new PowerPlantNumber(3), List.of(Resource.COAL), 1, 1);

    /**
     * The exact market plant is stored and its price is deducted.
     */
    @Test
    public void receivesTheExactPlantFromTheMarketAndPaysThePrice() {
        MoneyFake money = new MoneyFake(10);
        PlantsFake plants = new PlantsFake();

        boolean received = facade(money, plants, new ResourcesFake()).receivePowerPlant(PLANT, 4);

        assertTrue(received);
        assertSame(PLANT, plants.received);
        assertEquals(6, money.currentMoney());
    }

    /**
     * An over-limit plant is still paid for; the false return requests a removal after the bidding action.
     */
    @Test
    public void paysAndSignalsWhenPlayerGoesAboveThePlantLimit() {
        MoneyFake money = new MoneyFake(10);
        PlantsFake plants = new PlantsFake();
        plants.accept = false;

        boolean received = facade(money, plants, new ResourcesFake()).receivePowerPlant(PLANT, 4);

        assertFalse(received);
        assertSame(PLANT, plants.received);
        assertEquals(6, money.currentMoney());
    }

    /**
     * An unaffordable plant is rejected before it is added, leaving the board unchanged.
     */
    @Test
    public void rejectsUnaffordablePlantWithoutChangingTheBoard() {
        MoneyFake money = new MoneyFake(3);
        PlantsFake plants = new PlantsFake();

        assertThrows(IllegalArgumentException.class,
                () -> facade(money, plants, new ResourcesFake()).receivePowerPlant(PLANT, 4));

        assertNull(plants.received);
        assertEquals(3, money.currentMoney());
    }

    /**
     * The controller can ask the facade whether a removal prompt is required.
     */
    @Test
    public void reportsWhetherThePlayerIsAboveThePlantLimit() {
        PlantsFake plants = new PlantsFake();
        PlayerBoardFacade facade = facade(new MoneyFake(10), plants, new ResourcesFake());

        assertFalse(facade.isAbovePowerPlantLimit());
        plants.aboveLimit = true;
        assertTrue(facade.isAbovePowerPlantLimit());
    }

    /**
     * Removal is delegated to the resource component, which owns both tokens and plants.
     */
    @Test
    public void removesPlantThroughTheResourceComponentWithOriginalTokens() {
        PlantsFake plants = new PlantsFake();
        ResourcesFake resources = new ResourcesFake();
        List<Resource> removedResources = List.of(Resource.COAL, Resource.OIL, Resource.COAL);

        assertEquals(Optional.empty(),
                facade(new MoneyFake(10), plants, resources).removePowerPlant(PLANT.number(), removedResources));
        assertNull(plants.removed);
        assertEquals(PLANT.number(), resources.removed);
        assertEquals(removedResources, resources.removedResources);
    }

    /**
     * Null plants, plant numbers, lists and list elements are rejected.
     */
    @Test
    public void rejectsNullPlantNumbersAndResources() {
        PlayerBoardFacade facade = facade(new MoneyFake(10), new PlantsFake(), new ResourcesFake());

        assertThrows(NullPointerException.class, () -> facade.receivePowerPlant(null, 4));
        assertThrows(NullPointerException.class, () -> facade.removePowerPlant(null, List.of()));
        assertThrows(NullPointerException.class, () -> facade.removePowerPlant(PLANT.number(), null));
        assertThrows(IllegalArgumentException.class,
                () -> facade.removePowerPlant(PLANT.number(), Arrays.asList((Resource) null)));
    }

    /**
     * Successful plant use credits income for the supplied cities.
     */
    @Test
    public void creditsIncomeFromSuccessfullyUsedPowerPlants() {
        MoneyFake money = new MoneyFake(10);
        ResourcesFake resources = new ResourcesFake();
        resources.respondWith(Variant.success(3));

        Optional<RequestError> error = facade(money, new PlantsFake(), resources).usePowerPlants(PlayerColor.RED,
                List.of(PLANT.number()), List.of(Resource.COAL));

        assertEquals(Optional.empty(), error);
        assertEquals(13, money.currentMoney());
    }

    /**
     * A plant set that could supply more towns than the player owns pays only for the built towns (rulebook p. 6).
     */
    @Test
    public void creditsIncomeOnlyForThePlayersBuiltTowns() {
        MoneyFake money = new MoneyFake(10);
        ResourcesFake resources = new ResourcesFake();
        resources.respondWith(Variant.success(5));

        Optional<RequestError> error = facade(money, new PlantsFake(), resources, new TownsFake(3))
                .usePowerPlants(PlayerColor.RED, List.of(PLANT.number()), List.of(Resource.COAL));

        assertEquals(Optional.empty(), error);
        assertEquals(13, money.currentMoney());
    }

    /**
     * The clamped town count is converted by the real wallet using the rulebook payment table.
     */
    @Test
    public void creditsTheRulebookPaymentForTheClampedTownCount() {
        PlayerMoneyImpl money = new PlayerMoneyImpl(10);
        ResourcesFake resources = new ResourcesFake();
        resources.respondWith(Variant.success(5));

        Optional<RequestError> error = facade(money, new PlantsFake(), resources, new TownsFake(3))
                .usePowerPlants(PlayerColor.RED, List.of(PLANT.number()), List.of(Resource.COAL));

        assertEquals(Optional.empty(), error);
        assertEquals(54, money.currentMoney());
    }

    /**
     * A player with no built towns still earns the guaranteed minimum for supplying nothing.
     */
    @Test
    public void paysTheMinimumWhenThePlayerHasNoBuiltTowns() {
        PlayerMoneyImpl money = new PlayerMoneyImpl(10);
        ResourcesFake resources = new ResourcesFake();
        resources.respondWith(Variant.success(5));

        Optional<RequestError> error = facade(money, new PlantsFake(), resources, new TownsFake(0))
                .usePowerPlants(PlayerColor.RED, List.of(PLANT.number()), List.of(Resource.COAL));

        assertEquals(Optional.empty(), error);
        assertEquals(20, money.currentMoney());
    }

    /**
     * Failed plant use leaves the player's money unchanged.
     */
    @Test
    public void doesNotChangeMoneyWhenUsingPowerPlantsFails() {
        MoneyFake money = new MoneyFake(10);
        ResourcesFake resources = new ResourcesFake();
        RequestError failure = new RequestError("not enough coal");
        resources.respondWith(Variant.failure(failure));

        Optional<RequestError> error = facade(money, new PlantsFake(), resources).usePowerPlants(PlayerColor.RED,
                List.of(PLANT.number()), List.of(Resource.COAL));

        assertEquals(Optional.of(failure), error);
        assertEquals(10, money.currentMoney());
    }

    /**
     * State reports money, all resource counts and sorted plant numbers even when the collaborator returns them
     * unsorted.
     */
    @Test
    public void stateReportsMoneyResourcesAndSortedPowerPlants() {
        MoneyFake money = new MoneyFake(12);
        PlantsFake plants = new PlantsFake();
        plants.owned = List.of(new PowerPlantNumber(7), PLANT.number());
        ResourcesFake resources = new ResourcesFake();
        resources.stored = Map.of(Resource.COAL, 2, Resource.GARBAGE, 1);

        JSONObject state = new JSONObject(facade(money, plants, resources).state());

        assertEquals(12, state.getInt("money"));
        JSONObject stored = state.getJSONObject("resources");
        assertEquals(Set.of("coal", "oil", "garbage", "uranium"), stored.keySet());
        assertEquals(2, stored.getInt("coal"));
        assertEquals(0, stored.getInt("oil"));
        assertEquals(1, stored.getInt("garbage"));
        assertEquals(0, stored.getInt("uranium"));
        JSONArray powerPlants = state.getJSONArray("powerPlants");
        assertEquals(2, powerPlants.length());
        assertEquals(3, powerPlants.getInt(0));
        assertEquals(7, powerPlants.getInt(1));
    }

    /**
     * An empty board still produces valid JSON with all four resource keys present.
     */
    @Test
    public void stateHandlesEmptyPlantsAndResources() {
        JSONObject state = new JSONObject(facade(new MoneyFake(0), new PlantsFake(), new ResourcesFake()).state());

        assertEquals(0, state.getInt("money"));
        JSONObject stored = state.getJSONObject("resources");
        assertEquals(Set.of("coal", "oil", "garbage", "uranium"), stored.keySet());
        assertEquals(0, stored.getInt("coal"));
        assertEquals(0, stored.getInt("oil"));
        assertEquals(0, stored.getInt("garbage"));
        assertEquals(0, stored.getInt("uranium"));
        assertEquals(0, state.getJSONArray("powerPlants").length());
    }

    /**
     * Builds the facade under test from the supplied fakes.
     *
     * @param money
     *            the money fake
     * @param plants
     *            the power plants fake
     * @param resources
     *            the resources fake
     *
     * @return the facade under test
     */
    private static PlayerBoardFacade facade(final PlayerMoney money, final PlayerPowerPlants plants,
            final PlayerResources resources) {
        return facade(money, plants, resources, new TownsFake(20));
    }

    /**
     * Builds the facade under test with an explicit towns collaborator.
     *
     * @param money
     *            the money fake
     * @param plants
     *            the power plants fake
     * @param resources
     *            the resources fake
     * @param towns
     *            the towns fake
     *
     * @return the facade under test
     */
    private static PlayerBoardFacade facade(final PlayerMoney money, final PlayerPowerPlants plants,
            final PlayerResources resources, final Towns towns) {
        return new PlayerBoardFacadeImpl(money, plants, resources, towns);
    }

    /**
     * Minimal in-memory fake for {@link PlayerMoney}.
     */
    private static final class MoneyFake implements PlayerMoney {
        private int amount;

        private MoneyFake(final int amount) {
            this.amount = amount;
        }

        @Override
        public int currentMoney() {
            return amount;
        }

        @Override
        public boolean hasEnoughMoney(final int amount) {
            return this.amount >= amount;
        }

        @Override
        public void receiveMoney(final int numberOfTowns) {
            amount += numberOfTowns;
        }

        @Override
        public void spendMoney(final int amount) {
            if (!hasEnoughMoney(amount)) {
                throw new IllegalStateException("not enough money");
            }
            this.amount -= amount;
        }
    }

    /**
     * Minimal fake for {@link PlayerPowerPlants} that records calls made by the facade.
     */
    private static final class PlantsFake implements PlayerPowerPlants {
        private boolean accept = true;
        private boolean aboveLimit;
        private PowerPlant received;
        private PowerPlantNumber removed;
        private List<PowerPlantNumber> owned = List.of();

        @Override
        public PowerPlantNumber bestPowerPlantNumber() {
            return PLANT.number();
        }

        @Override
        public List<PowerPlantNumber> ownedPowerPlantNumbers() {
            return owned;
        }

        @Override
        public boolean receivePowerPlant(final PowerPlant pp) {
            received = pp;
            return accept;
        }

        @Override
        public boolean isAbovePowerPlantLimit() {
            return aboveLimit;
        }

        @Override
        public Optional<RequestError> removePowerPlant(final PowerPlantNumber ppn,
                final Map<Resource, Integer> newResources) {
            return Optional.empty();
        }

        @Override
        public int numberOfSuppliableCities(final Map<Resource, Integer> resources) {
            return 0;
        }

        @Override
        public boolean canStoreResources(final Map<Resource, Integer> resources) {
            return true;
        }

        @Override
        public Variant<Integer, RequestError> usePowerPlants(final List<PowerPlantNumber> ppns,
                final Map<Resource, Integer> resourcesToBurn) {
            return Variant.success(0);
        }
    }

    /**
     * Minimal fake for {@link Towns} that reports a fixed number of built houses.
     */
    private static final class TownsFake implements Towns {
        private final int houses;

        private TownsFake(final int houses) {
            this.houses = houses;
        }

        @Override
        public Variant<Integer, RequestError> buyHouses(final PlayerColor player, final List<String> townNames,
                final int maxMoney) {
            return Variant.success(0);
        }

        @Override
        public int getNumberOfHouses(final PlayerColor player) {
            return houses;
        }

        @Override
        public int getMaxNumberOfHouses() {
            return houses;
        }

        @Override
        public void startStep2() {
            // No-op fake.
        }

        @Override
        public void startStep3() {
            // No-op fake.
        }
    }

    /**
     * Minimal fake for {@link PlayerResources} with configurable stored resource counts and use result.
     */
    private static final class ResourcesFake implements PlayerResources {
        private Variant<Integer, RequestError> response = Variant.success(0);
        private Map<Resource, Integer> stored = Map.of();
        private PowerPlantNumber removed;
        private List<Resource> removedResources;

        private void respondWith(final Variant<Integer, RequestError> response) {
            this.response = response;
        }

        @Override
        public Map<Resource, Integer> getResources() {
            return Map.copyOf(stored);
        }

        @Override
        public Optional<RequestError> removePowerPlant(final PowerPlantNumber ppn,
                final List<Resource> removedResources) {
            removed = ppn;
            this.removedResources = removedResources;
            return Optional.empty();
        }

        @Override
        public int numberOfSuppliableCities() {
            return 0;
        }

        @Override
        public Optional<RequestError> buyResources(final List<Resource> resources) {
            return Optional.empty();
        }

        @Override
        public Variant<Integer, RequestError> usePowerPlants(final List<PowerPlantNumber> ppns,
                final List<Resource> resourcesToBurn) {
            return response;
        }
    }
}
