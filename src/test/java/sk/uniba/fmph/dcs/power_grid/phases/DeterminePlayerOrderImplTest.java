package sk.uniba.fmph.dcs.power_grid.phases;

import static org.junit.Assert.assertEquals;
import static sk.uniba.fmph.dcs.power_grid.PlayerColor.BLUE;
import static sk.uniba.fmph.dcs.power_grid.PlayerColor.RED;
import static sk.uniba.fmph.dcs.power_grid.PlayerColor.YELLOW;
import static sk.uniba.fmph.dcs.power_grid.Resource.COAL;

import java.util.List;
import java.util.Optional;
import java.util.Random;

import org.junit.Test;

import sk.uniba.fmph.dcs.power_grid.PlayerBoardFacade;
import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.PowerPlant;
import sk.uniba.fmph.dcs.power_grid.PowerPlantNumber;

/** Tests turn order and the separate, non-paying final scoring calculation. */
public class DeterminePlayerOrderImplTest {
    private static final List<PlayerColor> PLAYERS = List.of(RED, YELLOW, BLUE);

    @Test
    public void shufflesInitiallyThenSortsByCitiesAndHighestPlant() {
        PhaseTestSetup setup = new PhaseTestSetup(PLAYERS);
        setup.towns().setHouses(RED, 4);
        setup.towns().setHouses(YELLOW, 4);
        setup.towns().setHouses(BLUE, 2);
        setup.boards().get(YELLOW).receivePowerPlant(new PowerPlant(new PowerPlantNumber(13), List.of(), 0, 1), 0);
        setup.boards().get(BLUE).receivePowerPlant(new PowerPlant(new PowerPlantNumber(22), List.of(), 0, 2), 0);
        DeterminePlayerOrder order = new DeterminePlayerOrderImpl(PLAYERS, setup.boards(), setup.towns(),
                new Random(1));

        assertEquals(List.of(YELLOW, BLUE, RED), order.reorder());
        assertEquals(List.of(YELLOW, RED, BLUE), order.reorder());
    }

    @Test
    public void ranksByPoweredCitiesThenRemainingMoneyWithoutChangingBoards() {
        PhaseTestSetup setup = new PhaseTestSetup(PLAYERS);
        setup.towns().setHouses(RED, 2);
        setup.towns().setHouses(YELLOW, 6);
        setup.towns().setHouses(BLUE, 17);
        PlayerBoardFacade red = setup.boards().get(RED);
        PlayerBoardFacade yellow = setup.boards().get(YELLOW);
        PlayerBoardFacade blue = setup.boards().get(BLUE);
        red.receivePowerPlant(new PowerPlant(new PowerPlantNumber(33), List.of(), 0, 4), 0);
        yellow.receivePowerPlant(new PowerPlant(new PowerPlantNumber(10), List.of(COAL), 1, 2), 0);
        assertEquals(Optional.empty(), yellow.buyResources(List.of(COAL)));
        blue.receivePowerPlant(new PowerPlant(new PowerPlantNumber(50), List.of(COAL), 2, 6), 0);
        DeterminePlayerOrder order = new DeterminePlayerOrderImpl(PLAYERS, setup.boards(), setup.towns());
        String yellowBeforeScoring = yellow.state();

        assertEquals(List.of(RED, YELLOW, BLUE), order.gameResult());
        assertEquals(yellowBeforeScoring, yellow.state());
        assertEquals(50, red.currentMoney());
        assertEquals(50, blue.currentMoney());

        red.spendMoney(9);
        assertEquals(List.of(YELLOW, RED, BLUE), order.gameResult());
    }
}
