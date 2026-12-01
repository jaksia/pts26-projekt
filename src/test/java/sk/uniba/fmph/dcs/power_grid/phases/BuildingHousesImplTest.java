package sk.uniba.fmph.dcs.power_grid.phases;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static sk.uniba.fmph.dcs.power_grid.PlayerColor.BLUE;
import static sk.uniba.fmph.dcs.power_grid.PlayerColor.RED;
import static sk.uniba.fmph.dcs.power_grid.PlayerColor.YELLOW;

import java.util.List;

import org.junit.Test;

import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.Variant;

/** Tests Phase 4 turn order, payment and the transition to final scoring. */
public class BuildingHousesImplTest {
    private static final List<PlayerColor> ORDER = List.of(RED, YELLOW, BLUE);

    @Test
    public void reachingTheThresholdStillLetsEveryoneFinishBuilding() {
        PhaseTestSetup setup = new PhaseTestSetup(ORDER);
        setup.towns().setHouses(BLUE, 16);
        BuildingHouses phase = new BuildingHousesImpl(setup.boards(), setup.towns());
        phase.startPhase(ORDER);

        assertTrue(phase.buyHouses(RED, List.of("A")) instanceof Variant.Failure<?, ?>);
        assertEquals(Variant.success(PhaseStatus.PHASE_CONTINUES), phase.buyHouses(BLUE, List.of("B")));
        assertEquals(17, setup.towns().getNumberOfHouses(BLUE));
        assertEquals(40, setup.boards().get(BLUE).currentMoney());
        assertEquals(Variant.success(PhaseStatus.PHASE_CONTINUES), phase.buyHouses(YELLOW, List.of("C")));
        assertEquals(1, setup.towns().getNumberOfHouses(YELLOW));
        assertEquals(Variant.success(PhaseStatus.GAME_ENDS), phase.buyHouses(RED, List.of()));
        assertEquals(50, setup.boards().get(RED).currentMoney());
    }

    @Test
    public void rejectedOrderDoesNotChargeOrUseUpTheTurn() {
        PhaseTestSetup setup = new PhaseTestSetup(ORDER);
        BuildingHouses phase = new BuildingHousesImpl(setup.boards(), setup.towns());
        phase.startPhase(ORDER);

        assertTrue(phase.buyHouses(BLUE, List.of("A", "B", "C", "D", "E", "F")) instanceof Variant.Failure<?, ?>);
        assertEquals(50, setup.boards().get(BLUE).currentMoney());
        assertEquals(0, setup.towns().getNumberOfHouses(BLUE));
        assertEquals(Variant.success(PhaseStatus.PHASE_CONTINUES), phase.buyHouses(BLUE, List.of("A")));
        assertEquals(Variant.success(PhaseStatus.PHASE_CONTINUES), phase.buyHouses(YELLOW, List.of()));
        assertEquals(Variant.success(PhaseStatus.PHASE_ENDS), phase.buyHouses(RED, List.of()));
    }
}
