package sk.uniba.fmph.dcs.power_grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

import sk.uniba.fmph.dcs.power_grid.ConnectionsImpl.Edge;

/** Towns own houses; setup-owned connections supply their building costs. */
public class TownsImplTest {

    @Test
    public void firstHouseStartsANetworkForFree() {
        TownsImpl towns = towns();

        assertEquals(10, cost(towns.buyHouses(PlayerColor.RED, List.of("A"), 100)));
        assertEquals(1, towns.getNumberOfHouses(PlayerColor.RED));
    }

    @Test
    public void laterHousesPayConnectionCostsInTheGivenOrder() {
        TownsImpl towns = towns();
        towns.buyHouses(PlayerColor.RED, List.of("A"), 100);

        // A -> B costs 4, then B -> C costs 7; two houses add 20.
        assertEquals(31, cost(towns.buyHouses(PlayerColor.RED, List.of("B", "C"), 100)));
    }

    @Test
    public void secondHouseInOneCityNeedsStep3() {
        TownsImpl towns = towns();
        towns.buyHouses(PlayerColor.RED, List.of("A"), 100);

        assertTrue(towns.buyHouses(PlayerColor.RED, List.of("A"), 100) instanceof Variant.Failure<?, ?>);
        towns.startStep3();
        assertEquals(10, cost(towns.buyHouses(PlayerColor.RED, List.of("A"), 100)));
        assertEquals(2, towns.getNumberOfHouses(PlayerColor.RED));
    }

    @Test
    public void rejectedPurchaseDoesNotChangeTheBoard() {
        TownsImpl towns = towns();

        assertTrue(towns.buyHouses(PlayerColor.RED, List.of("A", "nowhere"), 100) instanceof Variant.Failure<?, ?>);
        assertTrue(towns.buyHouses(PlayerColor.RED, List.of("A"), 9) instanceof Variant.Failure<?, ?>);
        assertEquals(0, towns.getNumberOfHouses(PlayerColor.RED));
    }

    private static TownsImpl towns() {
        final List<Edge> edges = List.of(new Edge("A", "B", 4), new Edge("B", "C", 7));
        return new TownsImpl(new ConnectionsImpl(edges), List.of("A", "B", "C"));
    }

    private static int cost(final Variant<Integer, RequestError> result) {
        return ((Variant.Success<Integer, RequestError>) result).value();
    }
}
