package sk.uniba.fmph.dcs.power_grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
        assertEquals(6, money.getMoney());
    }

    /**
     * A plant rejected by the plant limit costs no money.
     */
    @Test
    public void doesNotPayWhenPlayerIsAboveThePlantLimit() {
        MoneyFake money = new MoneyFake(10);
        PlantsFake plants = new PlantsFake();
        plants.accept = false;

        boolean received = facade(money, plants, new ResourcesFake()).receivePowerPlant(PLANT, 4);

        assertFalse(received);
        assertEquals(10, money.getMoney());
    }

    /**
     * Removal uses the plant number and forwards counts of the discarded resources.
     */
    @Test
    public void removesPlantByItsNumberAndCountsRemovedResources() {
        PlantsFake plants = new PlantsFake();
        List<Resource> removedResources = List.of(Resource.COAL, Resource.OIL, Resource.COAL);

        assertEquals(Optional.empty(), facade(new MoneyFake(10), plants, new ResourcesFake())
                .removePowerPlant(PLANT.number(), removedResources));
        assertEquals(PLANT.number(), plants.removed);
        assertEquals(Map.of(Resource.COAL, 2, Resource.OIL, 1), plants.removedResources);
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
        assertEquals(13, money.getMoney());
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
        assertEquals(10, money.getMoney());
    }

    /**
     * Final scoring burns resources but does not pay income.
     */
    @Test
    public void finalScoringUsesPlantsWithoutPayingIncome() {
        MoneyFake money = new MoneyFake(10);
        ResourcesFake resources = new ResourcesFake();
        resources.respondWith(Variant.success(3));
        List<PowerPlantNumber> ppns = List.of(PLANT.number());
        List<Resource> resourcesToBurn = List.of(Resource.COAL);

        Optional<RequestError> error = facade(money, new PlantsFake(), resources)
                .usePowerPlantsForFinalScoring(PlayerColor.RED, ppns, resourcesToBurn);

        assertEquals(Optional.empty(), error);
        assertEquals(10, money.getMoney());
        assertSame(ppns, resources.usedPlants);
        assertSame(resourcesToBurn, resources.usedResources);
    }

    /**
     * Failed final scoring returns the error and pays no income.
     */
    @Test
    public void finalScoringReturnsErrorWithoutChangingMoney() {
        MoneyFake money = new MoneyFake(10);
        ResourcesFake resources = new ResourcesFake();
        RequestError failure = new RequestError("not enough coal");
        resources.respondWith(Variant.failure(failure));

        Optional<RequestError> error = facade(money, new PlantsFake(), resources)
                .usePowerPlantsForFinalScoring(PlayerColor.RED, List.of(PLANT.number()), List.of(Resource.COAL));

        assertEquals(Optional.of(failure), error);
        assertEquals(10, money.getMoney());
    }

    /**
     * Null arguments to final scoring are rejected.
     */
    @Test
    public void finalScoringRejectsNullArguments() {
        PlayerBoardFacade facade = facade(new MoneyFake(10), new PlantsFake(), new ResourcesFake());

        assertThrows(NullPointerException.class,
                () -> facade.usePowerPlantsForFinalScoring(null, List.of(), List.of()));
        assertThrows(NullPointerException.class,
                () -> facade.usePowerPlantsForFinalScoring(PlayerColor.RED, null, List.of()));
        assertThrows(NullPointerException.class,
                () -> facade.usePowerPlantsForFinalScoring(PlayerColor.RED, List.of(), null));
    }

    /**
     * State uses the fixed key order and sorts plant numbers even when the collaborator returns them unsorted.
     */
    @Test
    public void stateReportsMoneyResourcesAndSortedPowerPlants() {
        MoneyFake money = new MoneyFake(12);
        PlantsFake plants = new PlantsFake();
        plants.owned = List.of(new PowerPlantNumber(7), PLANT.number());
        ResourcesFake resources = new ResourcesFake();
        resources.stored = List.of(Resource.COAL, Resource.COAL, Resource.GARBAGE);

        String state = facade(money, plants, resources).state();

        assertEquals("{\"money\":12,\"resources\":{\"coal\":2,\"oil\":0,\"garbage\":1,\"uranium\":0},"
                + "\"powerPlants\":[3,7]}", state);
    }

    /**
     * An empty board still produces valid JSON with all four resource keys present.
     */
    @Test
    public void stateHandlesEmptyPlantsAndResources() {
        String state = facade(new MoneyFake(0), new PlantsFake(), new ResourcesFake()).state();

        assertEquals("{\"money\":0,\"resources\":{\"coal\":0,\"oil\":0,\"garbage\":0,\"uranium\":0},"
                + "\"powerPlants\":[]}", state);
    }

    /**
     * Builds the facade under test from the supplied fakes.
     */
    private static PlayerBoardFacade facade(PlayerMoney money, PlayerPowerPlants plants, PlayerResources resources) {
        return new PlayerBoardFacadeImpl(money, plants, resources);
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

        @Override
        public int getMoney() {
            return amount;
        }
    }

    /**
     * Minimal fake for {@link PlayerPowerPlants} that records calls made by the facade.
     */
    private static final class PlantsFake implements PlayerPowerPlants {
        private boolean accept = true;
        private PowerPlant received;
        private PowerPlantNumber removed;
        private Map<Resource, Integer> removedResources;
        private List<PowerPlantNumber> owned = List.of();

        @Override
        public PowerPlantNumber bestPowerPlant() {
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
        public Optional<RequestError> removePowerPlant(final PowerPlantNumber ppn,
                final Map<Resource, Integer> newResources) {
            removed = ppn;
            removedResources = newResources;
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
        public Variant<Integer, RequestError> usePowerPlant(final List<PowerPlantNumber> ppns,
                final Map<Resource, Integer> resourcesToBurn) {
            return Variant.success(0);
        }
    }

    /**
     * Minimal fake for {@link PlayerResources} with a configurable stored resource list and use result.
     */
    private static final class ResourcesFake implements PlayerResources {
        private Variant<Integer, RequestError> response = Variant.success(0);
        private List<PowerPlantNumber> usedPlants;
        private List<Resource> usedResources;
        private List<Resource> stored = List.of();

        private void respondWith(final Variant<Integer, RequestError> response) {
            this.response = response;
        }

        @Override
        public List<Resource> getResources() {
            return List.copyOf(stored);
        }

        @Override
        public Optional<RequestError> removePowerPlant(final PowerPlantNumber ppn,
                final List<Resource> removedResources) {
            return Optional.empty();
        }

        @Override
        public int numberOfConnectableCities() {
            return 0;
        }

        @Override
        public Optional<RequestError> buyResources(final List<Resource> resources) {
            return Optional.empty();
        }

        @Override
        public Variant<Integer, RequestError> usePowerPlant(final List<PowerPlantNumber> ppns,
                final List<Resource> resourcesToBurn) {
            usedPlants = ppns;
            usedResources = resourcesToBurn;
            return response;
        }
    }
}
