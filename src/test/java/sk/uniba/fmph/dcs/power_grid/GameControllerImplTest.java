package sk.uniba.fmph.dcs.power_grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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
 * Solitary tests for {@link GameControllerImpl}: phase routing, over-limit gating and state reporting.
 */
public class GameControllerImplTest {

    private static final PowerPlantNumber PLANT = new PowerPlantNumber(3);
    private static final List<PlayerColor> PLAYERS = List.of(PlayerColor.RED, PlayerColor.YELLOW, PlayerColor.BLUE);

    /**
     * A failed bidding action keeps the auction open and never starts the next phase.
     */
    @Test
    public void failedAuctionActionDoesNotAdvanceTheGame() {
        Fixture fixture = new Fixture();
        fixture.auction.result = Variant.failure(new RequestError("bid too low"));

        assertTrue(fixture.controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1).isPresent());

        assertEquals("AUCTION_POWER_PLANTS", phase(fixture.controller));
        assertEquals(0, fixture.buying.startCalls);
    }

    /**
     * An over-limit win blocks every other action, including a phase-ending bid, until the required removal succeeds.
     */
    @Test
    public void overLimitWinGatesTheAuctionAndDefersPhaseEnd() {
        Fixture fixture = new Fixture();
        fixture.auction.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.board(PlayerColor.RED).aboveLimit = true;

        assertTrue(fixture.controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1).isEmpty());
        assertEquals(0, fixture.buying.startCalls);

        assertTrue(fixture.controller.bidForCurrentPowerPlant(PlayerColor.YELLOW, 2).isPresent());
        assertTrue(fixture.controller.removePowerPlant(PlayerColor.YELLOW, PLANT, List.of()).isPresent());

        assertTrue(fixture.controller.removePowerPlant(PlayerColor.RED, PLANT, List.of()).isEmpty());
        assertEquals(1, fixture.auction.removeCalls);
        assertEquals(1, fixture.buying.startCalls);
        assertEquals(PLAYERS, fixture.buying.lastOrder);
        assertEquals("BUY_RESOURCES", phase(fixture.controller));
    }

    /**
     * A rejected removal leaves the gate active, so the auction still cannot advance.
     */
    @Test
    public void failedRemovalKeepsTheGateActive() {
        Fixture fixture = new Fixture();
        fixture.auction.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.auction.removeResult = Variant.failure(new RequestError("resources not stored"));
        fixture.board(PlayerColor.RED).aboveLimit = true;

        fixture.controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);
        assertTrue(fixture.controller.removePowerPlant(PlayerColor.RED, PLANT, List.of()).isPresent());

        assertEquals(0, fixture.buying.startCalls);
        assertTrue(fixture.board(PlayerColor.RED).aboveLimit);

        fixture.auction.removeResult = Variant.success(PhaseStatus.PHASE_CONTINUES);
        fixture.auction.onSuccessfulRemove.run();
        assertTrue(fixture.controller.removePowerPlant(PlayerColor.RED, PLANT, List.of()).isEmpty());
        assertEquals(1, fixture.buying.startCalls);
    }

    /**
     * Successful phases advance in rules order and a new round reorders the players exactly once.
     */
    @Test
    public void phasesAdvanceInOrderAndNewRoundReordersPlayers() {
        Fixture fixture = new Fixture();
        fixture.auction.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.buying.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.building.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.bureaucracy.result = Variant.success(PhaseStatus.PHASE_ENDS);

        assertTrue(fixture.controller.buyHouses(PlayerColor.RED, List.of()).isPresent());

        assertTrue(fixture.controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1).isEmpty());
        assertTrue(fixture.controller.buyResources(PlayerColor.RED, List.of(Resource.COAL)).isEmpty());
        assertTrue(fixture.controller.buyHouses(PlayerColor.RED, List.of()).isEmpty());
        assertTrue(fixture.controller.usePowerPlants(PlayerColor.RED, List.of(PLANT), List.of()).isEmpty());

        assertEquals(1, fixture.buying.startCalls);
        assertEquals(1, fixture.building.startCalls);
        assertEquals(1, fixture.bureaucracy.startCalls);
        assertEquals(2, fixture.order.reorderCalls);
        assertEquals(2, fixture.auction.startCalls);
        assertEquals(PLAYERS, fixture.bureaucracy.lastOrder);
        assertEquals("AUCTION_POWER_PLANTS", phase(fixture.controller));
    }

    /**
     * Game end is immediate and the serialized state reports the final ranking instead of a phase state.
     */
    @Test
    public void gameEndsImmediatelyAndReportsFinalResult() {
        Fixture fixture = new Fixture();
        fixture.auction.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.buying.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.building.result = Variant.success(PhaseStatus.GAME_ENDS);
        fixture.order.gameResult = List.of(PlayerColor.YELLOW, PlayerColor.RED, PlayerColor.BLUE);

        fixture.controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);
        fixture.controller.buyResources(PlayerColor.RED, List.of());
        assertTrue(fixture.controller.buyHouses(PlayerColor.RED, List.of()).isEmpty());

        JSONObject state = new JSONObject(fixture.controller.getState());
        assertEquals("GAME_END", state.getString("gamePhase"));
        assertEquals("YELLOW", state.getJSONArray("gameResult").getString(0));
        assertFalse(state.has("phaseState"));
        assertTrue(fixture.controller.buyResources(PlayerColor.RED, List.of()).isPresent());
    }

    /**
     * Step 3 is checked after the auction and again at the start of the next round.
     */
    @Test
    public void step3IsCheckedAfterAuctionAndBeforeNewRound() {
        Fixture fixture = new Fixture();
        fixture.auction.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.buying.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.building.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.bureaucracy.result = Variant.success(PhaseStatus.PHASE_ENDS);
        fixture.plantMarket.step3Start = true;

        fixture.controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1);
        assertEquals(1, fixture.step.step3Calls);

        fixture.controller.buyResources(PlayerColor.RED, List.of());
        fixture.controller.buyHouses(PlayerColor.RED, List.of());
        fixture.controller.usePowerPlants(PlayerColor.RED, List.of(PLANT), List.of());
        assertEquals(2, fixture.step.step3Calls);
    }

    /**
     * The serialized state exposes the current phase, step, player order and one entry per player.
     */
    @Test
    public void stateReportsPhaseStepOrderAndPlayers() {
        Fixture fixture = new Fixture();
        JSONObject state = new JSONObject(fixture.controller.getState());

        assertEquals("AUCTION_POWER_PLANTS", state.getString("gamePhase"));
        assertEquals(1, state.getInt("step"));
        assertEquals(PLAYERS.size(), state.getJSONArray("playerOrder").length());
        assertEquals("RED", state.getJSONArray("playerOrder").getString(0));
        assertEquals(PLAYERS.size(), state.getJSONArray("players").length());
        assertEquals(0, state.getJSONArray("areas").length());
        assertEquals("auction", state.getString("phaseState"));
    }

    /**
     * Area connectivity comes from the real map graphs rather than a synthetic 2x3 grid.
     */
    @Test
    public void gameMapUsesMapGraphConnectivity() {
        GameControllerImpl.GameMap germany = GameControllerImpl.GameMap.GERMANY;
        assertTrue(germany.isConnected(Set.of(1, 2, 3)));
        assertFalse(germany.isConnected(Set.of(1, 2, 5)));

        GameControllerImpl.GameMap usa = GameControllerImpl.GameMap.USA;
        assertTrue(usa.isConnected(Set.of(4, 6, 7)));
        assertFalse(usa.isConnected(Set.of(1, 2, 5)));
    }

    /**
     * The USA map has seven areas, and a disconnected zone is rejected.
     */
    @Test
    public void usaGameAcceptsAreaSeven() {
        GameControllerImpl controller = new GameControllerImpl(3, GameControllerImpl.GameMap.USA, Set.of(4, 6, 7));
        JSONArray areas = new JSONObject(controller.getState()).getJSONArray("areas");
        assertEquals(3, areas.length());
        assertEquals(7, areas.getInt(2));

        assertThrows(IllegalArgumentException.class,
                () -> new GameControllerImpl(3, GameControllerImpl.GameMap.USA, Set.of(1, 2, 5)));
    }

    /**
     * The production wiring with placeholders can complete a whole round even when nobody owns a power plant.
     */
    @Test
    public void placeholderGameCanCompleteOneRound() {
        GameControllerImpl controller = new GameControllerImpl(3, GameControllerImpl.GameMap.GERMANY, Set.of(1, 2, 3));

        assertTrue(controller.selectPowerPlantToBid(PlayerColor.RED, PLANT, 1).isEmpty());

        JSONObject afterAuction = new JSONObject(controller.getState());
        JSONArray order = afterAuction.getJSONArray("playerOrder");
        List<PlayerColor> players = new ArrayList<>();
        for (int i = 0; i < order.length(); i++) {
            players.add(PlayerColor.valueOf(order.getString(i)));
        }

        // Buying resources and houses run in reverse player order.
        for (int i = players.size() - 1; i >= 0; i--) {
            assertTrue(controller.buyResources(players.get(i), List.of()).isEmpty());
        }
        for (int i = players.size() - 1; i >= 0; i--) {
            assertTrue(controller.buyHouses(players.get(i), List.of()).isEmpty());
        }
        // Bureaucracy runs in player order.
        for (PlayerColor player : players) {
            assertTrue(controller.usePowerPlants(player, List.of(), List.of()).isEmpty());
        }

        assertEquals("AUCTION_POWER_PLANTS", phase(controller));
        assertEquals(3, new JSONObject(controller.getState()).getJSONArray("players").length());
    }

    private static String phase(final GameControllerImpl controller) {
        return new JSONObject(controller.getState()).getString("gamePhase");
    }

    /** Collects the fake collaborators and the controller under test. */
    private static final class Fixture {
        final FakeOrder order = new FakeOrder();
        final FakeAuction auction = new FakeAuction();
        final FakePhase buying = new FakePhase();
        final FakePhase building = new FakePhase();
        final FakePhase bureaucracy = new FakePhase();
        final FakeStep step = new FakeStep();
        final FakePlantMarket plantMarket = new FakePlantMarket();
        final Map<PlayerColor, FakeBoard> boards = new EnumMap<>(PlayerColor.class);
        final GameControllerImpl controller;

        Fixture() {
            for (PlayerColor color : PLAYERS) {
                boards.put(color, new FakeBoard());
            }
            auction.onSuccessfulRemove = () -> boards.get(PlayerColor.RED).aboveLimit = false;

            final Map<Integer, Map<Resource, Integer>> noRefill = new HashMap<>();
            final Map<Resource, Integer> none = new EnumMap<>(Resource.class);
            for (Resource resource : Resource.values()) {
                none.put(resource, 0);
            }
            for (int stepNumber = 1; stepNumber <= 3; stepNumber++) {
                noRefill.put(stepNumber, new EnumMap<>(none));
            }
            final ResourceMarket market = new ResourceMarket(new PlaceholderResourcePool(), List.of(), noRefill);

            controller = new GameControllerImpl(order, auction, buying, building, bureaucracy, step, plantMarket,
                    market, new ArrayList<>(boards.values()));
        }

        FakeBoard board(final PlayerColor player) {
            return boards.get(player);
        }
    }

    /** Deterministic order collaborator. */
    private static final class FakeOrder implements DeterminePlayerOrder {
        int reorderCalls;
        List<PlayerColor> gameResult = PLAYERS;

        @Override
        public List<PlayerColor> reorder() {
            reorderCalls++;
            return new ArrayList<>(PLAYERS);
        }

        @Override
        public List<PlayerColor> gameResult() {
            return gameResult;
        }
    }

    /** Auction fake that can gate removal and simulate a successful board-level removal. */
    private static final class FakeAuction implements AuctionPowerPlants {
        Variant<PhaseStatus, RequestError> result = Variant.success(PhaseStatus.PHASE_CONTINUES);
        Variant<PhaseStatus, RequestError> removeResult = Variant.success(PhaseStatus.PHASE_CONTINUES);
        Runnable onSuccessfulRemove = () -> {
        };
        int startCalls;
        int removeCalls;
        int lastPlayerId = -1;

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
        public Variant<PhaseStatus, RequestError> bidForCurrentPowerPlant(final int playerId, final int bid) {
            lastPlayerId = playerId;
            return result;
        }

        @Override
        public Variant<PhaseStatus, RequestError> doNotBidForCurrentPowerPlant(final int playerId) {
            lastPlayerId = playerId;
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
            return "auction";
        }
    }

    /** One fake serves all three non-auction phases; each fixture instance has its own result. */
    private static final class FakePhase implements BuyingResources, BuildingHouses, Bureaucracy {
        Variant<PhaseStatus, RequestError> result = Variant.success(PhaseStatus.PHASE_CONTINUES);
        int startCalls;
        List<PlayerColor> lastOrder = List.of();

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
            return result;
        }

        @Override
        public String getState() {
            return "";
        }
    }

    /** Step tracker fake. */
    private static final class FakeStep implements CheckAndBumpStep {
        int step2Calls;
        int step3Calls;

        @Override
        public int getStep() {
            return 1;
        }

        @Override
        public void checkAndBumpToStep2() {
            step2Calls++;
        }

        @Override
        public void checkAndBumpToStep3() {
            step3Calls++;
        }
    }

    /** Power plant market fake used only for the Step 3 trigger. */
    private static final class FakePlantMarket implements PowerPlantMarket {
        boolean step3Start;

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
    }

    /** Board fake whose over-limit flag is controlled by each test. */
    private static final class FakeBoard implements PlayerBoardFacade {
        boolean aboveLimit;

        @Override
        public PowerPlantNumber bestPowerPlantNumber() {
            return PLANT;
        }

        @Override
        public int outstandingMoney() {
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
            return "{}";
        }
    }
}
