package sk.uniba.fmph.dcs.power_grid.phases;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static sk.uniba.fmph.dcs.power_grid.PlayerColor.BLUE;
import static sk.uniba.fmph.dcs.power_grid.PlayerColor.RED;
import static sk.uniba.fmph.dcs.power_grid.Resource.COAL;

import java.util.List;
import java.util.Optional;

import org.junit.Test;

import sk.uniba.fmph.dcs.power_grid.PlayerBoardFacade;
import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.PowerPlant;
import sk.uniba.fmph.dcs.power_grid.PowerPlantNumber;
import sk.uniba.fmph.dcs.power_grid.Variant;

/** Tests resource-buying turns with the real player boards and resource market. */
public class BuyingResourcesImplTest {
    private static final List<PlayerColor> ORDER = List.of(RED, BLUE);

    @Test
    public void buysInReverseOrderAndChargesExactlyOnce() {
        PhaseTestSetup setup = new PhaseTestSetup(ORDER);
        PlayerBoardFacade blue = setup.boards().get(BLUE);
        blue.receivePowerPlant(new PowerPlant(new PowerPlantNumber(4), List.of(COAL), 1, 1), 0);
        BuyingResources phase = new BuyingResourcesImpl(setup.boards());
        phase.startPhase(ORDER);

        assertTrue(phase.buyResources(RED, List.of()) instanceof Variant.Failure<?, ?>);
        assertEquals(Variant.success(PhaseStatus.PHASE_CONTINUES), phase.buyResources(BLUE, List.of(COAL)));
        assertEquals(42, blue.currentMoney());
        assertEquals(1, blue.numberOfSuppliableCities());
        assertEquals(Optional.of(8), setup.market().getPrice(List.of(COAL)));
        assertEquals(Optional.empty(), setup.market().getPrice(List.of(COAL, COAL)));

        assertEquals(Variant.success(PhaseStatus.PHASE_ENDS), phase.buyResources(RED, List.of()));
        assertEquals(50, setup.boards().get(RED).currentMoney());
        assertEquals(Optional.of(8), setup.market().getPrice(List.of(COAL)));
        assertTrue(phase.buyResources(RED, List.of()) instanceof Variant.Failure<?, ?>);
    }

    @Test
    public void rejectedPurchaseLeavesMoneyStockAndTurnAvailable() {
        PhaseTestSetup setup = new PhaseTestSetup(ORDER);
        BuyingResources phase = new BuyingResourcesImpl(setup.boards());
        phase.startPhase(ORDER);

        assertTrue(phase.buyResources(BLUE, List.of(COAL)) instanceof Variant.Failure<?, ?>);
        assertEquals(50, setup.boards().get(BLUE).currentMoney());
        assertEquals(Optional.of(16), setup.market().getPrice(List.of(COAL, COAL)));
        assertEquals(Variant.success(PhaseStatus.PHASE_CONTINUES), phase.buyResources(BLUE, List.of()));
    }
}
