package sk.uniba.fmph.dcs.power_grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import sk.uniba.fmph.dcs.power_grid.phases.AuctionPowerPlants;
import sk.uniba.fmph.dcs.power_grid.phases.BuildingHouses;
import sk.uniba.fmph.dcs.power_grid.phases.BuyingResources;
import sk.uniba.fmph.dcs.power_grid.phases.Bureaucracy;
import sk.uniba.fmph.dcs.power_grid.phases.DeterminePlayerOrder;
import sk.uniba.fmph.dcs.power_grid.phases.PhaseStatus;

/**
 * Controller tests: setup happens once on the first move, then phase routing and the auction removal gate behave
 * exactly as before.
 */
public class GameControllerImplTest {

    private static final String BOARD_STATE = "{\"money\":0,\"resources\":{\"coal\":1,\"oil\":0,"
            + "\"garbage\":0,\"uranium\":0},\"powerPlants\":[3]}";
    private static final PowerPlantNumber PLANT = new PowerPlantNumber(3);
    private static final List<PlayerColor> PLAYERS = List.of(PlayerColor.RED, PlayerColor.YELLOW, PlayerColor.BLUE);
    private static final GameSetup.Config CONFIG = new GameSetup.Config(3, MapGraph.germany(), Set.of(1, 2, 3),
            new Random(7));

    @Test
    public void setupRunsOnFirstMoveOnly() {
        Fixture fixture = new Fixture();

        assertEquals(0, fixture.setup().calls());
        assertEquals("NOT_STARTED", phase(fixture.controller()));
        assertEquals(0, fixture.setup().calls());

        fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);
        assertEquals(1, fixture.setup().calls());
        assertEquals(1, fixture.auction().startCalls());

        fixture.controller().buyResources(PlayerColor.RED, List.of());
        assertEquals(1, fixture.setup().calls());
    }

    @Test
    public void failedAuctionActionDoesNotAdvanceTheGame() {
        Fixture fixture = new Fixture();
        fixture.auction().setResult(Variant.failure(new RequestError("bid too low")));

        assertTrue(fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1).isPresent());
        assertEquals("AUCTION_POWER_PLANTS", phase(fixture.controller()));
        assertEquals(0, fixture.buying().startCalls());
    }

    @Test
    public void selectingNuclearPlantOnGermanyDisablesUraniumRefill() {
        Fixture fixture = new Fixture(uraniumRefillMarket());

        finishRound(fixture, new PowerPlantNumber(39));

        assertEquals(0, uranium(fixture));
    }

    @Test
    public void selectingOtherPlantKeepsUraniumRefill() {
        Fixture fixture = new Fixture(uraniumRefillMarket());

        finishRound(fixture, PLANT);

        assertEquals(1, uranium(fixture));
    }

    @Test
    public void failedNuclearSelectionDoesNotDisableUraniumRefill() {
        Fixture fixture = new Fixture(uraniumRefillMarket());
        fixture.auction().setResult(Variant.failure(new RequestError("bid too low")));

        assertTrue(
                fixture.controller().selectPowerPlantToBid(PlayerColor.RED, new PowerPlantNumber(39), 1).isPresent());
        finishRound(fixture, PLANT);

        assertEquals(1, uranium(fixture));
    }

    @Test
    public void nuclearPlantOnOtherMapKeepsUraniumRefill() {
        Fixture fixture = new Fixture(MapGraph.usa().name(), uraniumRefillMarket());

        finishRound(fixture, new PowerPlantNumber(39));

        assertEquals(1, uranium(fixture));
    }

    @Test
    public void overLimitWinGatesTheAuctionAndDefersPhaseEnd() {
        Fixture fixture = new Fixture();
        fixture.auction().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.board(PlayerColor.RED).setAboveLimit(true);

        assertTrue(fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1).isEmpty());
        assertEquals(0, fixture.buying().startCalls());
        assertTrue(fixture.controller().bidForCurrentPowerPlant(PlayerColor.YELLOW, 2).isPresent());
        assertTrue(fixture.controller().removePowerPlant(PlayerColor.YELLOW, PLANT, List.of()).isPresent());

        assertTrue(fixture.controller().removePowerPlant(PlayerColor.RED, PLANT, List.of()).isEmpty());
        assertEquals(1, fixture.auction().removeCalls());
        assertEquals(1, fixture.buying().startCalls());
        assertEquals(PLAYERS, fixture.buying().lastOrder());
        assertEquals("BUY_RESOURCES", phase(fixture.controller()));
    }

    @Test
    public void failedRemovalKeepsTheGateActive() {
        Fixture fixture = new Fixture();
        fixture.auction().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.auction().setRemoveResult(Variant.failure(new RequestError("resources not stored")));
        fixture.board(PlayerColor.RED).setAboveLimit(true);

        fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);
        assertTrue(fixture.controller().removePowerPlant(PlayerColor.RED, PLANT, List.of()).isPresent());
        assertEquals(0, fixture.buying().startCalls());
        assertTrue(fixture.board(PlayerColor.RED).isAboveLimit());

        fixture.auction().setRemoveResult(Variant.success(PhaseStatus.PHASE_CONTINUES));
        fixture.auction().runOnSuccessfulRemove();
        assertTrue(fixture.controller().removePowerPlant(PlayerColor.RED, PLANT, List.of()).isEmpty());
        assertEquals(1, fixture.buying().startCalls());
    }

    @Test
    public void phasesAdvanceInOrderAndNewRoundReordersPlayers() {
        Fixture fixture = new Fixture();
        fixture.auction().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.buying().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.building().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.bureaucracy().setResult(Variant.success(PhaseStatus.PHASE_ENDS));

        assertTrue(fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1).isEmpty());
        assertTrue(fixture.controller().buyResources(PlayerColor.RED, List.of(Resource.COAL)).isEmpty());
        assertTrue(fixture.controller().buyHouses(PlayerColor.RED, List.of()).isEmpty());
        assertTrue(fixture.controller().usePowerPlants(PlayerColor.RED, List.of(PLANT), List.of()).isEmpty());

        assertEquals(1, fixture.buying().startCalls());
        assertEquals(1, fixture.building().startCalls());
        assertEquals(1, fixture.bureaucracy().startCalls());
        assertEquals(3, fixture.order().reorderCalls());
        assertEquals(2, fixture.auction().startCalls());
        assertEquals(PLAYERS, fixture.bureaucracy().lastOrder());
        assertEquals("AUCTION_POWER_PLANTS", phase(fixture.controller()));

        fixture.auction().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        assertTrue(fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1).isEmpty());
        assertEquals(3, fixture.order().reorderCalls());
        assertEquals(2, fixture.buying().startCalls());
    }

    @Test
    public void firstAuctionReordersBuyingAndBuildingPlayers() {
        Fixture fixture = new Fixture();
        fixture.auction().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.buying().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        List<PlayerColor> reordered = List.of(PlayerColor.BLUE, PlayerColor.RED, PlayerColor.YELLOW);
        fixture.order().setOrders(List.of(PLAYERS, reordered));

        assertTrue(fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1).isEmpty());

        assertEquals(2, fixture.order().reorderCalls());
        assertEquals(reordered, fixture.buying().lastOrder());

        assertTrue(fixture.controller().buyResources(PlayerColor.RED, List.of()).isEmpty());
        assertEquals(reordered, fixture.building().lastOrder());
    }

    @Test
    public void gameEndsImmediatelyAndReportsFinalResult() {
        Fixture fixture = new Fixture();
        fixture.auction().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.buying().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.building().setResult(Variant.success(PhaseStatus.GAME_ENDS));
        fixture.order().setGameResult(List.of(PlayerColor.YELLOW, PlayerColor.RED, PlayerColor.BLUE));

        fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);
        fixture.controller().buyResources(PlayerColor.RED, List.of());
        assertTrue(fixture.controller().buyHouses(PlayerColor.RED, List.of()).isEmpty());

        JSONObject state = new JSONObject(fixture.controller().getState());
        assertEquals("GAME_END", state.getString("gamePhase"));
        assertEquals("YELLOW", state.getJSONArray("gameResult").getString(0));
        assertFalse(state.has("phaseState"));
        assertEquals("RED", state.getJSONObject("towns").getJSONArray("Aachen").getString(0));
        assertEquals(3, state.getJSONObject("powerPlantMarket").getJSONArray("top").getInt(0));
        assertEquals(4, state.getJSONObject("powerPlantMarket").getJSONArray("bottom").getInt(0));
        assertTrue(fixture.controller().buyResources(PlayerColor.RED, List.of()).isPresent());
    }

    @Test
    public void step3IsCheckedAfterAuctionAndBeforeNewRound() {
        Fixture fixture = new Fixture();
        fixture.auction().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.buying().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.building().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.bureaucracy().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.plantMarket().setStep3Start(true);

        fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);
        assertEquals(1, fixture.step().step3Calls());
        fixture.controller().buyResources(PlayerColor.RED, List.of());
        fixture.controller().buyHouses(PlayerColor.RED, List.of());
        fixture.controller().usePowerPlants(PlayerColor.RED, List.of(PLANT), List.of());
        assertEquals(2, fixture.step().step3Calls());
    }

    @Test
    public void stateReportsPhaseStepOrderAndPlayers() {
        Fixture fixture = new Fixture();
        fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);

        JSONObject state = new JSONObject(fixture.controller().getState());
        assertEquals("AUCTION_POWER_PLANTS", state.getString("gamePhase"));
        assertFalse(state.has("gameResult"));
        assertEquals(1, state.getInt("step"));
        assertEquals(PLAYERS.size(), state.getJSONArray("playerOrder").length());
        assertEquals("RED", state.getJSONArray("playerOrder").getString(0));
        JSONObject players = state.getJSONObject("players");
        assertEquals(PLAYERS.size(), players.length());
        JSONObject red = players.getJSONObject("RED");
        assertEquals(0, red.getInt("money"));
        assertEquals(1, red.getJSONObject("resources").getInt("coal"));
        assertEquals(3, red.getJSONArray("powerPlants").getInt(0));
        assertEquals(0, state.getJSONArray("areas").length());
        JSONObject phaseState = state.getJSONObject("phaseState");
        assertEquals("AUCTION_POWER_PLANTS", phaseState.getString("phase"));
        assertTrue(phaseState.getBoolean("active"));
        assertEquals("RED", state.getJSONObject("towns").getJSONArray("Aachen").getString(0));
        assertEquals(3, state.getJSONObject("powerPlantMarket").getJSONArray("top").getInt(0));
        assertEquals(4, state.getJSONObject("powerPlantMarket").getJSONArray("bottom").getInt(0));
    }

    @Test
    public void notStartedStateReportsEmptySections() {
        Fixture fixture = new Fixture();

        JSONObject state = new JSONObject(fixture.controller.getState());
        assertEquals("NOT_STARTED", state.getString("gamePhase"));
        assertTrue(state.getJSONObject("resourceMarket").isEmpty());
        assertTrue(state.getJSONObject("towns").isEmpty());
        assertTrue(state.getJSONObject("powerPlantMarket").isEmpty());
        assertTrue(state.getJSONObject("players").isEmpty());
        assertFalse(state.has("phaseState"));
        assertFalse(state.has("gameResult"));
    }

    @Test
    public void phaseStateFromImplementedPhaseIsEmbeddedAsJsonObject() {
        GameControllerImpl controller = new GameControllerImpl(3, MapGraph.germany(), Set.of(1, 2, 3));
        controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);

        JSONObject phaseState = new JSONObject(controller.getState()).getJSONObject("phaseState");

        assertEquals("BUY_RESOURCES", phaseState.getString("phase"));
        assertTrue(phaseState.getBoolean("active"));
        assertEquals(PLAYERS.size(), phaseState.getJSONArray("turnOrder").length());
        assertTrue(phaseState.getJSONObject("details").isEmpty());
    }

    @Test
    public void blankPhaseStateIsReportedAsEmptyObject() {
        Fixture fixture = new Fixture();
        fixture.auction().setState("");
        fixture.board(PlayerColor.RED).setAboveLimit(true);

        fixture.controller().selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);

        JSONObject state = new JSONObject(fixture.controller().getState());
        assertEquals("AUCTION_POWER_PLANTS", state.getString("gamePhase"));
        assertTrue(state.getJSONObject("phaseState").isEmpty());
    }

    @Test
    public void mapConnectivityIsCheckedByTheMapItself() {
        assertTrue(MapGraph.germany().areasAreConnected(Set.of(1, 2, 3)));
        assertFalse(MapGraph.germany().areasAreConnected(Set.of(1, 2, 5)));
        assertTrue(MapGraph.usa().areasAreConnected(Set.of(1, 2, 3)));
        assertFalse(MapGraph.usa().areasAreConnected(Set.of(1, 2, 5)));
    }

    @Test
    public void invalidAreaSelectionFailsOnFirstMoveNotInConstructor() {
        GameControllerImpl controller = new GameControllerImpl(3, MapGraph.usa(), Set.of(1, 2, 5));

        assertEquals("NOT_STARTED", phase(controller));
        assertThrows(IllegalArgumentException.class, () -> controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1));
        assertEquals("NOT_STARTED", phase(controller));
    }

    @Test
    public void usaGameAcceptsAreaSix() {
        GameControllerImpl controller = new GameControllerImpl(3, MapGraph.usa(), Set.of(4, 5, 6));

        controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);
        JSONArray areas = new JSONObject(controller.getState()).getJSONArray("areas");
        assertEquals(3, areas.length());
        assertEquals(6, areas.getInt(2));
    }

    @Test
    public void productionSetupCanCompleteOneRound() {
        GameControllerImpl controller = new GameControllerImpl(3, MapGraph.germany(), Set.of(1, 2, 3));

        assertTrue(controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1).isEmpty());
        JSONArray order = new JSONObject(controller.getState()).getJSONArray("playerOrder");
        List<PlayerColor> players = new ArrayList<>();
        for (int i = 0; i < order.length(); i++) {
            players.add(PlayerColor.valueOf(order.getString(i)));
        }

        // Buying and building run in reverse player order; bureaucracy runs in player order.
        List<PlayerColor> reverse = new ArrayList<>(players);
        Collections.reverse(reverse);
        for (PlayerColor player : reverse) {
            assertTrue(controller.buyResources(player, List.of()).isEmpty());
        }
        for (PlayerColor player : reverse) {
            assertTrue(controller.buyHouses(player, List.of()).isEmpty());
        }
        for (PlayerColor player : players) {
            assertTrue(controller.usePowerPlants(player, List.of(), List.of()).isEmpty());
        }

        assertEquals("AUCTION_POWER_PLANTS", phase(controller));
        assertEquals(3, new JSONObject(controller.getState()).getJSONObject("players").length());
    }

    private static String phase(final GameControllerImpl controller) {
        return new JSONObject(controller.getState()).getString("gamePhase");
    }

    private static int uranium(final Fixture fixture) {
        return new JSONObject(fixture.controller().getState()).getJSONObject("resourceMarket").getInt("uranium");
    }

    private static void finishRound(final Fixture fixture, final PowerPlantNumber selectedPlant) {
        fixture.auction().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.buying().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.building().setResult(Variant.success(PhaseStatus.PHASE_ENDS));
        fixture.refillOnUsePowerPlants();

        assertTrue(fixture.controller().selectPowerPlantToBid(PlayerColor.RED, selectedPlant, 1).isEmpty());
        assertTrue(fixture.controller().buyResources(PlayerColor.RED, List.of()).isEmpty());
        assertTrue(fixture.controller().buyHouses(PlayerColor.RED, List.of()).isEmpty());
        assertTrue(fixture.controller().usePowerPlants(PlayerColor.RED, List.of(), List.of()).isEmpty());
    }

    /** Builds the controller with a fake setup holding all phase collaborators. */
    private static final class Fixture {
        private final FakeOrder order = new FakeOrder();
        private final FakeAuction auction = new FakeAuction();
        private final FakePhase buying = new FakePhase();
        private final FakePhase building = new FakePhase();
        private final FakePhase bureaucracy = new FakePhase();
        private final FakeStep step = new FakeStep();
        private final FakePlantMarket plantMarket = new FakePlantMarket();
        private final Map<PlayerColor, FakeBoard> boards = new EnumMap<>(PlayerColor.class);
        private final ResourceMarket market;
        private final FakeSetup setup;
        private final GameControllerImpl controller;

        Fixture() {
            this(MapGraph.germany().name(), emptyMarket());
        }

        Fixture(final ResourceMarket market) {
            this(MapGraph.germany().name(), market);
        }

        Fixture(final String mapName, final ResourceMarket market) {
            for (PlayerColor color : PLAYERS) {
                boards.put(color, new FakeBoard());
            }
            this.market = market;
            auction.setOnSuccessfulRemove(() -> boards.get(PlayerColor.RED).setAboveLimit(false));
            setup = new FakeSetup(() -> new GameSetup.Result(order.reorder(), mapName, Set.of(), order, auction, buying,
                    building, bureaucracy, step, plantMarket, market, new FakeTowns(),
                    new EnumMap<PlayerColor, PlayerBoardFacade>(boards)));
            controller = new GameControllerImpl(setup, CONFIG);
        }

        FakeOrder order() {
            return order;
        }

        FakeAuction auction() {
            return auction;
        }

        FakePhase buying() {
            return buying;
        }

        FakePhase building() {
            return building;
        }

        FakePhase bureaucracy() {
            return bureaucracy;
        }

        FakeStep step() {
            return step;
        }

        FakePlantMarket plantMarket() {
            return plantMarket;
        }

        FakeSetup setup() {
            return setup;
        }

        GameControllerImpl controller() {
            return controller;
        }

        ResourceMarket market() {
            return market;
        }

        void refillOnUsePowerPlants() {
            bureaucracy.setResult(Variant.success(PhaseStatus.PHASE_ENDS));
            bureaucracy.onUsePowerPlants(market::refill);
        }

        FakeBoard board(final PlayerColor player) {
            return boards.get(player);
        }
    }

    private static ResourceMarket emptyMarket() {
        final Map<Integer, Map<Resource, Integer>> noRefill = new HashMap<>();
        final Map<Resource, Integer> none = new EnumMap<>(Resource.class);
        for (Resource resource : Resource.values()) {
            none.put(resource, 0);
        }
        for (int stepNumber = 1; stepNumber <= 3; stepNumber++) {
            noRefill.put(stepNumber, new EnumMap<>(none));
        }
        return new ResourceMarket(new PlaceholderResourcePool(), List.of(), noRefill);
    }

    private static ResourceMarket uraniumRefillMarket() {
        final Map<Integer, Map<Resource, Integer>> pattern = new HashMap<>();
        for (int stepNumber = 1; stepNumber <= 3; stepNumber++) {
            final Map<Resource, Integer> amounts = new EnumMap<>(Resource.class);
            amounts.put(Resource.COAL, 0);
            amounts.put(Resource.OIL, 0);
            amounts.put(Resource.GARBAGE, 0);
            amounts.put(Resource.URANIUM, 1);
            pattern.put(stepNumber, amounts);
        }
        return new ResourceMarket(new FullPool(), List.of(), pattern);
    }

    /** Calls the supplied builder once, on the first player action. */
    private static final class FakeSetup implements GameSetup {
        private final Supplier<Result> builder;
        private int calls;

        FakeSetup(final Supplier<Result> builder) {
            this.builder = builder;
        }

        int calls() {
            return calls;
        }

        @Override
        public Result create(final Config config) {
            calls++;
            return builder.get();
        }
    }

    /** Deterministic order collaborator. */
    private static final class FakeOrder implements DeterminePlayerOrder {
        private final List<List<PlayerColor>> orders = new ArrayList<>(List.of(PLAYERS));
        private int reorderCalls;
        private List<PlayerColor> gameResult = PLAYERS;

        int reorderCalls() {
            return reorderCalls;
        }

        void setOrders(final List<List<PlayerColor>> orders) {
            this.orders.clear();
            this.orders.addAll(orders);
        }

        void setGameResult(final List<PlayerColor> gameResult) {
            this.gameResult = gameResult;
        }

        @Override
        public List<PlayerColor> reorder() {
            List<PlayerColor> result = orders.get(Math.min(reorderCalls, orders.size() - 1));
            reorderCalls++;
            return new ArrayList<>(result);
        }

        @Override
        public List<PlayerColor> gameResult() {
            return gameResult;
        }
    }

    /** Auction fake that can gate removal and simulate a successful board-level removal. */
    private static final class FakeAuction implements AuctionPowerPlants {
        private Variant<PhaseStatus, RequestError> result = Variant.success(PhaseStatus.PHASE_CONTINUES);
        private Variant<PhaseStatus, RequestError> removeResult = Variant.success(PhaseStatus.PHASE_CONTINUES);
        private Runnable onSuccessfulRemove = () -> {
        };
        private String state = "{\"phase\":\"AUCTION_POWER_PLANTS\",\"active\":true,"
                + "\"turnOrder\":[],\"currentPlayer\":null,\"details\":{}}";
        private int startCalls;
        private int removeCalls;

        void setResult(final Variant<PhaseStatus, RequestError> result) {
            this.result = result;
        }

        void setRemoveResult(final Variant<PhaseStatus, RequestError> removeResult) {
            this.removeResult = removeResult;
        }

        void setOnSuccessfulRemove(final Runnable onSuccessfulRemove) {
            this.onSuccessfulRemove = onSuccessfulRemove;
        }

        void setState(final String state) {
            this.state = state;
        }

        void runOnSuccessfulRemove() {
            onSuccessfulRemove.run();
        }

        int startCalls() {
            return startCalls;
        }

        int removeCalls() {
            return removeCalls;
        }

        @Override
        public void startPhase(final List<PlayerColor> playerOrder) {
            startCalls++;
        }

        @Override
        public Variant<PhaseStatus, RequestError> selectPowerPlantToBid(final PlayerColor player,
                final PowerPlantNumber ppn, final int firstBid) {
            return result;
        }

        @Override
        public Variant<PhaseStatus, RequestError> doNotWantPowerPlant(final PlayerColor player) {
            return result;
        }

        @Override
        public Variant<PhaseStatus, RequestError> bidForCurrentPowerPlant(final PlayerColor player, final int bid) {
            return result;
        }

        @Override
        public Variant<PhaseStatus, RequestError> doNotBidForCurrentPowerPlant(final PlayerColor player) {
            return result;
        }

        @Override
        public Variant<PhaseStatus, RequestError> removePowerPlant(final PlayerColor player, final PowerPlantNumber ppn,
                final List<Resource> resources) {
            removeCalls++;
            if (removeResult instanceof Variant.Success<?, ?>) {
                onSuccessfulRemove.run();
            }
            return removeResult;
        }

        @Override
        public String getState() {
            return state;
        }
    }

    /** One fake serves all three non-auction phases. */
    private static final class FakePhase implements BuyingResources, BuildingHouses, Bureaucracy {
        private Variant<PhaseStatus, RequestError> result = Variant.success(PhaseStatus.PHASE_CONTINUES);
        private Runnable onUsePowerPlants = () -> {
        };
        private int startCalls;
        private List<PlayerColor> lastOrder = List.of();

        void setResult(final Variant<PhaseStatus, RequestError> result) {
            this.result = result;
        }

        void onUsePowerPlants(final Runnable action) {
            this.onUsePowerPlants = action;
        }

        int startCalls() {
            return startCalls;
        }

        List<PlayerColor> lastOrder() {
            return lastOrder;
        }

        @Override
        public void startPhase(final List<PlayerColor> playerOrder) {
            startCalls++;
            lastOrder = List.copyOf(playerOrder);
        }

        @Override
        public Variant<PhaseStatus, RequestError> buyResources(final PlayerColor player,
                final List<Resource> resources) {
            return result;
        }

        @Override
        public Variant<PhaseStatus, RequestError> buyHouses(final PlayerColor player, final List<String> townNames) {
            return result;
        }

        @Override
        public Variant<PhaseStatus, RequestError> usePowerPlants(final PlayerColor player,
                final List<PowerPlantNumber> ppns, final List<Resource> resourcesToBurn) {
            onUsePowerPlants.run();
            return result;
        }

        @Override
        public String getState() {
            return "";
        }
    }

    /** Step tracker fake. */
    private static final class FakeStep implements CheckAndBumpStep {
        private int step3Calls;

        int step3Calls() {
            return step3Calls;
        }

        @Override
        public int getStep() {
            return 1;
        }

        @Override
        public void checkAndBumpToStep2() {
            // No-op fake.
        }

        @Override
        public void checkAndBumpToStep3() {
            step3Calls++;
        }
    }

    /** Towns fake exposing a fixed state fragment. */
    private static final class FakeTowns implements Towns {
        @Override
        public Variant<Integer, RequestError> buyHouses(final PlayerColor player, final List<String> townNames,
                final int maxMoney) {
            return Variant.success(0);
        }

        @Override
        public int getNumberOfHouses(final PlayerColor player) {
            return 0;
        }

        @Override
        public int getMaxNumberOfHouses() {
            return 0;
        }

        @Override
        public void startStep2() {
            // No-op fake.
        }

        @Override
        public void startStep3() {
            // No-op fake.
        }

        @Override
        public String toString() {
            return "{\"Aachen\":[\"RED\"]}";
        }
    }

    /** Power plant market fake used only for the Step 3 trigger. */
    private static final class FakePlantMarket implements PowerPlantMarket {
        private boolean step3Start;

        void setStep3Start(final boolean step3Start) {
            this.step3Start = step3Start;
        }

        @Override
        public Optional<RequestError> canTakePowerPlant(final PowerPlantNumber ppn, final int price) {
            return Optional.empty();
        }

        @Override
        public PowerPlant takePowerPlant(final PowerPlantNumber ppn) {
            return new PowerPlant(PLANT, List.of(), 0, 1);
        }

        @Override
        public void removeDiscountedPowerPlant(final int value) {
            // No-op fake.
        }

        @Override
        public void removePowerPlantsCheaperThan(final int value) {
            // No-op fake.
        }

        @Override
        public void prepareNextTurn() {
            // No-op fake.
        }

        @Override
        public boolean isStep3Start() {
            return step3Start;
        }

        @Override
        public void startStep2() {
            // No-op fake.
        }

        @Override
        public void startStep3() {
            // No-op fake.
        }

        @Override
        public String toString() {
            return "{\"top\":[3],\"bottom\":[4]}";
        }
    }

    /** Board fake whose over-limit flag is controlled by each test. */
    private static final class FakeBoard implements PlayerBoardFacade {
        private boolean aboveLimit;

        void setAboveLimit(final boolean aboveLimit) {
            this.aboveLimit = aboveLimit;
        }

        boolean isAboveLimit() {
            return aboveLimit;
        }

        @Override
        public PowerPlantNumber bestPowerPlantNumber() {
            return PLANT;
        }

        @Override
        public int currentMoney() {
            return 0;
        }

        @Override
        public void spendMoney(final int amount) {
            // No-op fake.
        }

        @Override
        public int numberOfSuppliableCities() {
            return 0;
        }

        @Override
        public boolean isAbovePowerPlantLimit() {
            return aboveLimit;
        }

        @Override
        public boolean hasEnoughMoney(final int amount) {
            return true;
        }

        @Override
        public boolean receivePowerPlant(final PowerPlant plant, final int price) {
            return !aboveLimit;
        }

        @Override
        public Optional<RequestError> removePowerPlant(final PowerPlantNumber ppn,
                final List<Resource> removedResources) {
            return Optional.empty();
        }

        @Override
        public Optional<RequestError> buyResources(final List<Resource> resources) {
            return Optional.empty();
        }

        @Override
        public Optional<RequestError> usePowerPlants(final PlayerColor player, final List<PowerPlantNumber> ppns,
                final List<Resource> resourcesToBurn) {
            return Optional.empty();
        }

        @Override
        public String state() {
            return BOARD_STATE;
        }
    }

    /** Resource pool that can always satisfy refill requests. */
    private static final class FullPool implements InterfaceResourcePoolResourceMarket {
        @Override
        public boolean canTakeResourcesFromStorageSpace(final List<Resource> resources) {
            return false;
        }

        @Override
        public void getFromStorageSpace(final List<Resource> resources) {
            throw new AssertionError("Unexpected storage request.");
        }

        @Override
        public List<Resource> takeResources(final List<Resource> resources) {
            return List.copyOf(resources);
        }

        @Override
        public String getStateString() {
            return "{}";
        }
    }
}
