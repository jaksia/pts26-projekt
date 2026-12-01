package sk.uniba.fmph.dcs.power_grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.Test;

/** Tests for {@link PowerGridGameAdapter}. */
public class PowerGridGameAdapterTest {

    private static final int BLUE_ID = 2;
    private static final PlayerColor BLUE = PlayerColor.BLUE;
    private static final String STATE = "{\"gamePhase\":\"AUCTION_POWER_PLANTS\"}";

    /** Plant selection converts both ids and returns the controller state. */
    @Test
    public void selectPowerPlantToBidConvertsArguments() {
        FakeController controller = new FakeController();
        PowerGridGameAdapter adapter = new PowerGridGameAdapter(controller);

        assertSuccess(adapter.selectPowerPlantToBid(BLUE_ID, 3, 7));

        assertEquals(1, controller.calls);
        assertEquals(BLUE, controller.player);
        assertEquals(new PowerPlantNumber(3), controller.plant);
        assertEquals(7, controller.bid);
        assertEquals(1, controller.stateCalls);
    }

    /** Declining a plant forwards only the converted player. */
    @Test
    public void doNotWantPowerPlantConvertsPlayer() {
        FakeController controller = new FakeController();

        assertSuccess(new PowerGridGameAdapter(controller).doNotWantPowerPlant(BLUE_ID));

        assertEquals(1, controller.calls);
        assertEquals(BLUE, controller.player);
    }

    /** A bid forwards the converted player and the unchanged amount. */
    @Test
    public void bidForCurrentPowerPlantConvertsPlayer() {
        FakeController controller = new FakeController();

        assertSuccess(new PowerGridGameAdapter(controller).bidForCurrentPowerPlant(BLUE_ID, 12));

        assertEquals(1, controller.calls);
        assertEquals(BLUE, controller.player);
        assertEquals(12, controller.bid);
    }

    /** Declining a bid forwards only the converted player. */
    @Test
    public void doNotBidForCurrentPowerPlantConvertsPlayer() {
        FakeController controller = new FakeController();

        assertSuccess(new PowerGridGameAdapter(controller).doNotBidForCurrentPowerPlant(BLUE_ID));

        assertEquals(1, controller.calls);
        assertEquals(BLUE, controller.player);
    }

    /** Removal converts the plant number and the discarded resource codes. */
    @Test
    public void removePowerPlantConvertsPlantAndResources() {
        FakeController controller = new FakeController();

        assertSuccess(new PowerGridGameAdapter(controller).removePowerPlant(BLUE_ID, 7, "COU"));

        assertEquals(1, controller.calls);
        assertEquals(BLUE, controller.player);
        assertEquals(new PowerPlantNumber(7), controller.removedPlant);
        assertEquals(List.of(Resource.COAL, Resource.OIL, Resource.URANIUM), controller.removedResources);
    }

    /** Buying resources preserves the order and duplicates in the encoded string. */
    @Test
    public void buyResourcesConvertsEveryResource() {
        FakeController controller = new FakeController();

        assertSuccess(new PowerGridGameAdapter(controller).buyResources(BLUE_ID, "CCOUG"));

        assertEquals(1, controller.calls);
        assertEquals(BLUE, controller.player);
        assertEquals(List.of(Resource.COAL, Resource.COAL, Resource.OIL, Resource.URANIUM, Resource.GARBAGE),
                controller.resources);
    }

    /** House purchases pass the town list through unchanged. */
    @Test
    public void buyHousesForwardsTownNames() {
        FakeController controller = new FakeController();
        List<String> towns = List.of("aachen", "koln");

        assertSuccess(new PowerGridGameAdapter(controller).buyHouses(BLUE_ID, towns));

        assertEquals(1, controller.calls);
        assertEquals(BLUE, controller.player);
        assertEquals(towns, controller.townNames);
    }

    /** Power plant use converts plant numbers and burn resources. */
    @Test
    public void usePowerPlantsConvertsPlantsAndResources() {
        FakeController controller = new FakeController();

        assertSuccess(new PowerGridGameAdapter(controller).usePowerPlants(BLUE_ID, List.of(3, 7, 42), "CG"));

        assertEquals(1, controller.calls);
        assertEquals(BLUE, controller.player);
        assertEquals(List.of(new PowerPlantNumber(3), new PowerPlantNumber(7), new PowerPlantNumber(42)),
                controller.plants);
        assertEquals(List.of(Resource.COAL, Resource.GARBAGE), controller.burnedResources);
    }

    /** An empty resource string produces an empty resource list. */
    @Test
    public void emptyResourceStringProducesEmptyList() {
        FakeController controller = new FakeController();

        assertSuccess(new PowerGridGameAdapter(controller).buyResources(BLUE_ID, ""));

        assertEquals(List.of(), controller.resources);
    }

    /** Controller errors are returned without requesting the state. */
    @Test
    public void controllerErrorBecomesFailure() {
        FakeController controller = new FakeController();
        controller.response = Optional.of(new RequestError("bid too low"));

        assertFailure(new PowerGridGameAdapter(controller).selectPowerPlantToBid(BLUE_ID, 3, 1), "bid too low");

        assertEquals(1, controller.calls);
        assertEquals(0, controller.stateCalls);
    }

    /** Player ids outside the color ordinals never reach the controller. */
    @Test
    public void unknownPlayerIdsAreRejected() {
        FakeController controller = new FakeController();
        PowerGridGameAdapter adapter = new PowerGridGameAdapter(controller);

        assertFailure(adapter.doNotWantPowerPlant(-1), "Unknown player id: -1");
        assertFailure(adapter.doNotWantPowerPlant(6), "Unknown player id: 6");

        assertEquals(0, controller.calls);
    }

    /** Invalid power plant numbers never reach the controller. */
    @Test
    public void invalidPowerPlantNumberIsRejected() {
        FakeController controller = new FakeController();

        assertFailure(new PowerGridGameAdapter(controller).selectPowerPlantToBid(BLUE_ID, 2, 1),
                "Invalid power plant number: 2");

        assertEquals(0, controller.calls);
    }

    /** Unknown resource codes never reach the controller. */
    @Test
    public void unknownResourceCodeIsRejected() {
        FakeController controller = new FakeController();

        assertFailure(new PowerGridGameAdapter(controller).buyResources(BLUE_ID, "CX"), "Unknown resource code: X");

        assertEquals(0, controller.calls);
    }

    /** Null resource strings never reach the controller. */
    @Test
    public void nullResourceStringIsRejected() {
        FakeController controller = new FakeController();

        assertFailure(new PowerGridGameAdapter(controller).buyResources(BLUE_ID, null), "resources must not be null");

        assertEquals(0, controller.calls);
    }

    /** Null plant lists and null elements never reach the controller. */
    @Test
    public void invalidPowerPlantListsAreRejected() {
        FakeController controller = new FakeController();
        PowerGridGameAdapter adapter = new PowerGridGameAdapter(controller);

        assertFailure(adapter.usePowerPlants(BLUE_ID, null, ""), "powerPlantNumbers must not be null");
        assertFailure(adapter.usePowerPlants(BLUE_ID, Arrays.asList((Integer) null), ""),
                "powerPlantNumbers must not contain null values");

        assertEquals(0, controller.calls);
    }

    /** Null town lists and null elements never reach the controller. */
    @Test
    public void invalidTownListsAreRejected() {
        FakeController controller = new FakeController();
        PowerGridGameAdapter adapter = new PowerGridGameAdapter(controller);

        assertFailure(adapter.buyHouses(BLUE_ID, null), "townNames must not be null");
        assertFailure(adapter.buyHouses(BLUE_ID, Arrays.asList((String) null)),
                "townNames must not contain null values");

        assertEquals(0, controller.calls);
    }

    /** Removal rejects null resource strings just like buying does. */
    @Test
    public void nullRemovedResourcesAreRejected() {
        FakeController controller = new FakeController();

        assertFailure(new PowerGridGameAdapter(controller).removePowerPlant(BLUE_ID, 3, null),
                "resources must not be null");

        assertEquals(0, controller.calls);
    }

    /**
     * Asserts that a call returned the controller state.
     *
     * @param result
     *            result returned by the adapter
     */
    private static void assertSuccess(final Variant<SerializedGameState, RequestError> result) {
        assertTrue(result instanceof Variant.Success<?, ?>);
        if (result instanceof Variant.Success<SerializedGameState, RequestError> success) {
            assertEquals(new SerializedGameState(STATE), success.value());
        }
    }

    /**
     * Asserts that a call failed with the expected description.
     *
     * @param result
     *            result returned by the adapter
     * @param description
     *            expected error description
     */
    private static void assertFailure(final Variant<SerializedGameState, RequestError> result,
            final String description) {
        assertTrue(result instanceof Variant.Failure<?, ?>);
        if (result instanceof Variant.Failure<SerializedGameState, RequestError> failure) {
            assertEquals(description, failure.error().description());
        }
    }

    /** Controller fake recording translated arguments. */
    private static final class FakeController implements GameController {
        private Optional<RequestError> response = Optional.empty();
        private int calls;
        private int stateCalls;
        private PlayerColor player;
        private PowerPlantNumber plant;
        private PowerPlantNumber removedPlant;
        private int bid;
        private List<Resource> resources;
        private List<Resource> removedResources;
        private List<Resource> burnedResources;
        private List<String> townNames;
        private List<PowerPlantNumber> plants;

        @Override
        public int numberOfPlayers() {
            return PlayerColor.values().length;
        }

        @Override
        public Optional<RequestError> selectPowerPlantToBid(final PlayerColor player, final PowerPlantNumber ppn,
                final int firstBid) {
            calls++;
            this.player = player;
            plant = ppn;
            bid = firstBid;
            return response;
        }

        @Override
        public Optional<RequestError> doNotWantPowerPlant(final PlayerColor player) {
            calls++;
            this.player = player;
            return response;
        }

        @Override
        public Optional<RequestError> bidForCurrentPowerPlant(final PlayerColor player, final int bid) {
            calls++;
            this.player = player;
            this.bid = bid;
            return response;
        }

        @Override
        public Optional<RequestError> doNotBidForCurrentPowerPlant(final PlayerColor player) {
            calls++;
            this.player = player;
            return response;
        }

        @Override
        public Optional<RequestError> removePowerPlant(final PlayerColor player, final PowerPlantNumber ppn,
                final List<Resource> resources) {
            calls++;
            this.player = player;
            removedPlant = ppn;
            removedResources = resources;
            return response;
        }

        @Override
        public Optional<RequestError> buyResources(final PlayerColor player, final List<Resource> resources) {
            calls++;
            this.player = player;
            this.resources = resources;
            return response;
        }

        @Override
        public Optional<RequestError> buyHouses(final PlayerColor player, final List<String> townNames) {
            calls++;
            this.player = player;
            this.townNames = townNames;
            return response;
        }

        @Override
        public Optional<RequestError> usePowerPlants(final PlayerColor player, final List<PowerPlantNumber> ppns,
                final List<Resource> resourcesToBurn) {
            calls++;
            this.player = player;
            plants = ppns;
            burnedResources = resourcesToBurn;
            return response;
        }

        @Override
        public String getState() {
            stateCalls++;
            return STATE;
        }
    }
}
