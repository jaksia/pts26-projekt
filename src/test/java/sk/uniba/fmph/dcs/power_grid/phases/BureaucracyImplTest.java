package sk.uniba.fmph.dcs.power_grid.phases;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.Test;

import sk.uniba.fmph.dcs.power_grid.CheckAndBumpStep;
import sk.uniba.fmph.dcs.power_grid.CheckAndBumpStepImpl;
import sk.uniba.fmph.dcs.power_grid.InterfaceResourcePoolResourceMarket;
import sk.uniba.fmph.dcs.power_grid.PlayerBoardFacade;
import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.PowerPlant;
import sk.uniba.fmph.dcs.power_grid.PowerPlantMarket;
import sk.uniba.fmph.dcs.power_grid.PowerPlantNumber;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Resource;
import sk.uniba.fmph.dcs.power_grid.ResourceMarket;
import sk.uniba.fmph.dcs.power_grid.Variant;

/**
 * Tests for the normal {@link BureaucracyImpl} phase.
 */
public class BureaucracyImplTest {

    private static final PowerPlantNumber POWER_PLANT_NUMBER = new PowerPlantNumber(3);
    private static final List<PowerPlantNumber> PLANTS = List.of(POWER_PLANT_NUMBER);
    private static final List<Resource> FUEL = List.of(Resource.COAL);

    /**
     * The last player's successful turn delegates plant use to the board and refreshes both markets.
     */
    @Test
    public void normalPhaseUsesPlantsAndRefreshesMarketsAtEnd() {
        Fixture fixture = new Fixture(PlayerColor.RED);
        fixture.bureaucracy.startPhase(List.of(PlayerColor.RED));

        Variant<PhaseStatus, RequestError> result = fixture.bureaucracy.usePowerPlants(PlayerColor.RED, PLANTS, FUEL);

        assertEquals(PhaseStatus.PHASE_ENDS, status(result));
        assertEquals(1, fixture.board(PlayerColor.RED).usePowerPlantsCalls);
        assertEquals(1, fixture.step.bumpToStep2Calls);
        assertEquals(Resource.values().length, fixture.pool.takeCalls);
        assertEquals(1, fixture.plantMarket.prepareNextTurnCalls);
    }

    /**
     * Plant use is rejected before the phase starts and does not touch any board.
     */
    @Test
    public void usePowerPlantsRequiresThePhaseToBeStarted() {
        Fixture fixture = new Fixture(PlayerColor.RED);

        assertFailure(fixture.bureaucracy.usePowerPlants(PlayerColor.RED, PLANTS, FUEL));

        assertEquals(0, fixture.board(PlayerColor.RED).usePowerPlantsCalls);
        assertEquals(0, fixture.pool.takeCalls);
        assertEquals(0, fixture.plantMarket.prepareNextTurnCalls);
    }

    /**
     * Players must follow the turn order, and a rejected player does not consume a turn.
     */
    @Test
    public void usePowerPlantsRespectsTurnOrder() {
        Fixture fixture = new Fixture(PlayerColor.RED, PlayerColor.BLUE);
        fixture.bureaucracy.startPhase(List.of(PlayerColor.RED, PlayerColor.BLUE));

        assertFailure(fixture.bureaucracy.usePowerPlants(PlayerColor.BLUE, PLANTS, FUEL));

        assertEquals(PhaseStatus.PHASE_CONTINUES,
                status(fixture.bureaucracy.usePowerPlants(PlayerColor.RED, PLANTS, FUEL)));
        assertEquals(0, fixture.pool.takeCalls);
        assertEquals(0, fixture.plantMarket.prepareNextTurnCalls);
        assertEquals(PhaseStatus.PHASE_ENDS,
                status(fixture.bureaucracy.usePowerPlants(PlayerColor.BLUE, PLANTS, FUEL)));
        assertEquals(1, fixture.board(PlayerColor.RED).usePowerPlantsCalls);
        assertEquals(1, fixture.board(PlayerColor.BLUE).usePowerPlantsCalls);
    }

    /**
     * A board-level failure keeps the phase open and leaves the markets untouched.
     */
    @Test
    public void failedPlantUseKeepsThePhaseOpen() {
        Fixture fixture = new Fixture(PlayerColor.RED);
        fixture.bureaucracy.startPhase(List.of(PlayerColor.RED));
        fixture.board(PlayerColor.RED).useResult = Optional.of(new RequestError("not enough coal"));

        assertFailure(fixture.bureaucracy.usePowerPlants(PlayerColor.RED, PLANTS, FUEL));

        assertEquals(1, fixture.board(PlayerColor.RED).usePowerPlantsCalls);
        assertEquals(0, fixture.pool.takeCalls);
        assertEquals(0, fixture.plantMarket.prepareNextTurnCalls);
    }

    @Test
    public void startsStepTwoPaysIncomeAndRefillsWithSpentFuel() {
        List<PlayerColor> order = List.of(PlayerColor.RED, PlayerColor.BLUE, PlayerColor.YELLOW);
        PhaseTestSetup setup = new PhaseTestSetup(order);
        setup.towns().setHouses(PlayerColor.RED, 1);
        setup.towns().setHouses(PlayerColor.BLUE, 7);
        PlayerBoardFacade red = setup.boards().get(PlayerColor.RED);
        red.receivePowerPlant(new PowerPlant(POWER_PLANT_NUMBER, FUEL, 1, 2), 0);
        assertEquals(Optional.empty(), red.buyResources(FUEL));
        PlantMarketFake plantMarket = new PlantMarketFake();
        CheckAndBumpStep step = new CheckAndBumpStepImpl(setup.towns(), setup.market(), plantMarket, order.size());
        Bureaucracy phase = new BureaucracyImpl(setup.boards(), setup.market(), plantMarket, step);

        phase.startPhase(order);
        assertEquals(2, step.getStep());
        assertEquals(1, plantMarket.startStep2Calls);
        assertEquals(Variant.success(PhaseStatus.PHASE_CONTINUES), phase.usePowerPlants(PlayerColor.RED, PLANTS, FUEL));
        assertEquals(64, red.currentMoney());
        assertEquals(0, red.numberOfSuppliableCities());
        assertEquals(Optional.empty(), setup.market().getPrice(List.of(Resource.COAL, Resource.COAL)));

        assertEquals(Variant.success(PhaseStatus.PHASE_CONTINUES),
                phase.usePowerPlants(PlayerColor.BLUE, List.of(), List.of()));
        assertEquals(60, setup.boards().get(PlayerColor.BLUE).currentMoney());
        assertEquals(Variant.success(PhaseStatus.PHASE_ENDS),
                phase.usePowerPlants(PlayerColor.YELLOW, List.of(), List.of()));
        assertEquals(Optional.of(16), setup.market().getPrice(List.of(Resource.COAL, Resource.COAL)));
        assertEquals(1, plantMarket.prepareNextTurnCalls);
    }

    @SuppressWarnings("unchecked")
    private static PhaseStatus status(final Variant<PhaseStatus, RequestError> result) {
        assertTrue(result instanceof Variant.Success<?, ?>);
        return ((Variant.Success<PhaseStatus, RequestError>) result).value();
    }

    private static void assertFailure(final Variant<PhaseStatus, RequestError> result) {
        assertTrue(result instanceof Variant.Failure<?, ?>);
    }

    private static Map<Integer, Map<Resource, Integer>> noRefillPattern() {
        Map<Resource, Integer> none = new EnumMap<>(Resource.class);
        for (Resource resource : Resource.values()) {
            none.put(resource, 0);
        }
        Map<Integer, Map<Resource, Integer>> pattern = new HashMap<>();
        for (int step = 1; step <= 3; step++) {
            pattern.put(step, new EnumMap<>(none));
        }
        return pattern;
    }

    private static final class Fixture {
        private final Map<PlayerColor, BoardFake> boards = new EnumMap<>(PlayerColor.class);
        private final PoolFake pool = new PoolFake();
        private final ResourceMarket market = new ResourceMarket(pool, List.of(), noRefillPattern());
        private final PlantMarketFake plantMarket = new PlantMarketFake();
        private final StepFake step = new StepFake();
        private final Bureaucracy bureaucracy;

        private Fixture(final PlayerColor... players) {
            Map<PlayerColor, PlayerBoardFacade> facades = new EnumMap<>(PlayerColor.class);
            for (PlayerColor player : players) {
                BoardFake board = new BoardFake();
                boards.put(player, board);
                facades.put(player, board);
            }
            bureaucracy = new BureaucracyImpl(facades, market, plantMarket, step);
        }

        private BoardFake board(final PlayerColor player) {
            return boards.get(player);
        }
    }

    private static final class BoardFake implements PlayerBoardFacade {
        private Optional<RequestError> useResult = Optional.empty();
        private int usePowerPlantsCalls;

        @Override
        public PowerPlantNumber bestPowerPlantNumber() {
            return POWER_PLANT_NUMBER;
        }

        @Override
        public int currentMoney() {
            return 0;
        }

        @Override
        public void spendMoney(final int amount) {
            // no-op
        }

        @Override
        public int numberOfSuppliableCities() {
            return 3;
        }

        @Override
        public boolean isAbovePowerPlantLimit() {
            return false;
        }

        @Override
        public boolean hasEnoughMoney(final int amount) {
            return true;
        }

        @Override
        public boolean receivePowerPlant(final PowerPlant plant, final int price) {
            return true;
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
            usePowerPlantsCalls++;
            return useResult;
        }

        @Override
        public String state() {
            return "";
        }
    }

    private static final class PoolFake implements InterfaceResourcePoolResourceMarket {
        private int takeCalls;

        @Override
        public boolean canTakeResourcesFromStorageSpace(final List<Resource> resources) {
            return true;
        }

        @Override
        public void getFromStorageSpace(final List<Resource> resources) {
            // no-op
        }

        @Override
        public List<Resource> takeResources(final List<Resource> resources) {
            takeCalls++;
            return resources;
        }

        @Override
        public String getStateString() {
            return "";
        }
    }

    private static final class PlantMarketFake implements PowerPlantMarket {
        private int prepareNextTurnCalls;
        private int startStep2Calls;

        @Override
        public Optional<RequestError> canTakePowerPlant(final PowerPlantNumber ppn, final int price) {
            return Optional.empty();
        }

        @Override
        public PowerPlant takePowerPlant(final PowerPlantNumber ppn) {
            return null;
        }

        @Override
        public void removeDiscountedPowerPlant(final int value) {
            // no-op
        }

        @Override
        public void removePowerPlantsCheaperThan(final int value) {
            // no-op
        }

        @Override
        public void prepareNextTurn() {
            prepareNextTurnCalls++;
        }

        @Override
        public boolean isStep3Start() {
            return false;
        }

        @Override
        public void startStep2() {
            startStep2Calls++;
        }

        @Override
        public void startStep3() {
            // no-op
        }
    }

    private static final class StepFake implements CheckAndBumpStep {
        private int bumpToStep2Calls;

        @Override
        public int getStep() {
            return 1;
        }

        @Override
        public void checkAndBumpToStep2() {
            bumpToStep2Calls++;
        }

        @Override
        public void checkAndBumpToStep3() {
            // no-op
        }
    }
}
