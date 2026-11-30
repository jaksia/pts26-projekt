package sk.uniba.fmph.dcs.power_grid.phases;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

import sk.uniba.fmph.dcs.power_grid.CheckAndBumpStep;
import sk.uniba.fmph.dcs.power_grid.InterfaceResourcePoolResourceMarket;
import sk.uniba.fmph.dcs.power_grid.PlayerBoardFacade;
import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.PowerPlant;
import sk.uniba.fmph.dcs.power_grid.PowerPlantMarket;
import sk.uniba.fmph.dcs.power_grid.PowerPlantNumber;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Resource;
import sk.uniba.fmph.dcs.power_grid.ResourceMarket;
import sk.uniba.fmph.dcs.power_grid.Towns;
import sk.uniba.fmph.dcs.power_grid.Variant;

/**
 * Tests the serialized state of the three implemented phases.
 */
public class PhaseStateTest {

    private static final String BOARD_STATE = "{\"money\":12,\"resources\":{\"coal\":2,\"oil\":0,"
            + "\"garbage\":1,\"uranium\":0},\"powerPlants\":[3,7]}";

    private Map<PlayerColor, PlayerBoardFacade> boards;

    @Before
    public void setUp() {
        boards = new EnumMap<>(PlayerColor.class);
        boards.put(PlayerColor.RED, new BoardFake());
        boards.put(PlayerColor.BLUE, new BoardFake());
    }

    @Test
    public void buyingStateUsesReversedOrderAndReportsCurrentPlayer() {
        BuyingResourcesImpl phase = new BuyingResourcesImpl(boards);
        phase.startPhase(List.of(PlayerColor.RED, PlayerColor.BLUE));

        JSONObject state = new JSONObject(phase.getState());

        assertEquals("BUY_RESOURCES", state.getString("phase"));
        assertTrue(state.getBoolean("active"));
        assertEquals("BLUE", state.getString("currentPlayer"));
        assertEquals("BLUE", state.getJSONArray("turnOrder").getString(0));
        assertEquals("RED", state.getJSONArray("turnOrder").getString(1));
        assertTrue(state.getJSONObject("details").isEmpty());
        assertBoards(state);
    }

    @Test
    public void buyingStateReportsNoCurrentPlayerAfterPhaseEnds() {
        BuyingResourcesImpl phase = new BuyingResourcesImpl(boards);
        phase.startPhase(List.of(PlayerColor.RED, PlayerColor.BLUE));
        phase.buyResources(PlayerColor.BLUE, List.of());
        phase.buyResources(PlayerColor.RED, List.of());

        JSONObject state = new JSONObject(phase.getState());

        assertFalse(state.getBoolean("active"));
        assertTrue(state.isNull("currentPlayer"));
    }

    @Test
    public void buildingStateUsesReversedOrder() {
        BuildingHousesImpl phase = new BuildingHousesImpl(boards, new TownsFake());
        phase.startPhase(List.of(PlayerColor.RED, PlayerColor.BLUE));

        JSONObject state = new JSONObject(phase.getState());

        assertEquals("BUY_HOUSES", state.getString("phase"));
        assertTrue(state.getBoolean("active"));
        assertEquals("BLUE", state.getString("currentPlayer"));
        assertEquals("BLUE", state.getJSONArray("turnOrder").getString(0));
        assertBoards(state);
    }

    @Test
    public void bureaucracyStateUsesPlayOrder() {
        BureaucracyImpl phase = new BureaucracyImpl(boards, market(), new PlantMarketFake(), new StepFake());
        phase.startPhase(List.of(PlayerColor.RED, PlayerColor.BLUE));

        JSONObject state = new JSONObject(phase.getState());

        assertEquals("BUREAUCRACY", state.getString("phase"));
        assertTrue(state.getBoolean("active"));
        assertEquals("RED", state.getString("currentPlayer"));
        assertEquals("RED", state.getJSONArray("turnOrder").getString(0));
        assertBoards(state);
    }

    private void assertBoards(final JSONObject state) {
        JSONObject players = state.getJSONObject("players");
        assertEquals(2, players.length());
        assertEquals(12, players.getJSONObject("RED").getInt("money"));
        assertEquals(2, players.getJSONObject("BLUE").getJSONObject("resources").getInt("coal"));
        assertEquals(7, players.getJSONObject("BLUE").getJSONArray("powerPlants").getInt(1));
    }

    private static ResourceMarket market() {
        Map<Integer, Map<Resource, Integer>> pattern = new HashMap<>();
        for (int step = 1; step <= 3; step++) {
            Map<Resource, Integer> none = new EnumMap<>(Resource.class);
            for (Resource resource : Resource.values()) {
                none.put(resource, 0);
            }
            pattern.put(step, none);
        }
        return new ResourceMarket(new PoolFake(), List.of(), pattern);
    }

    private static final class BoardFake implements PlayerBoardFacade {
        @Override
        public PowerPlantNumber bestPowerPlantNumber() {
            return new PowerPlantNumber(7);
        }

        @Override
        public int outstandingMoney() {
            return 12;
        }

        @Override
        public void spendMoney(final int amount) {
            // no-op
        }

        @Override
        public int numberOfSuppliableCities() {
            return 0;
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
            return Optional.empty();
        }

        @Override
        public String state() {
            return BOARD_STATE;
        }
    }

    private static final class TownsFake implements Towns {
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
        public String toString() {
            return "{}";
        }

        @Override
        public void startStep2() {
            // no-op
        }

        @Override
        public void startStep3() {
            // no-op
        }
    }

    private static final class PoolFake implements InterfaceResourcePoolResourceMarket {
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
            return List.of();
        }

        @Override
        public String getStateString() {
            return "{}";
        }
    }

    private static final class PlantMarketFake implements PowerPlantMarket {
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
            // no-op
        }

        @Override
        public boolean isStep3Start() {
            return false;
        }

        @Override
        public void startStep2() {
            // no-op
        }

        @Override
        public void startStep3() {
            // no-op
        }
    }

    private static final class StepFake implements CheckAndBumpStep {
        @Override
        public int getStep() {
            return 1;
        }

        @Override
        public void checkAndBumpToStep2() {
            // no-op
        }

        @Override
        public void checkAndBumpToStep3() {
            // no-op
        }
    }
}
