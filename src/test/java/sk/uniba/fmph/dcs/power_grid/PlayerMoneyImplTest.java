package sk.uniba.fmph.dcs.power_grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.json.JSONObject;
import org.junit.Test;

/** Tests for {@link PlayerMoneyImpl}. */
public class PlayerMoneyImplTest {

    @Test
    public void startsAtConfiguredBalanceAndExposesColor() {
        PlayerMoneyImpl money = new PlayerMoneyImpl(PlayerColor.RED, 50);

        assertEquals(PlayerColor.RED, money.color());
        assertEquals(50, money.currentMoney());
        assertEquals(50, PlayerMoneyImpl.STARTING_MONEY);
    }

    @Test
    public void defaultConstructorStartsAtFifty() {
        PlayerMoneyImpl money = new PlayerMoneyImpl(PlayerColor.PURPLE);

        assertEquals(50, money.currentMoney());
    }

    @Test
    public void constructorRejectsNullColorAndNegativeStartingMoney() {
        assertThrows(IllegalArgumentException.class, () -> new PlayerMoneyImpl(null));
        assertThrows(IllegalArgumentException.class, () -> new PlayerMoneyImpl(PlayerColor.RED, -1));
    }

    @Test
    public void paysTheExactRulebookAmountForEverySupportedTownCount() {
        List<Integer> expected = List.of(10, 22, 33, 44, 54, 64, 73, 82, 90, 98, 105, 112, 118, 124, 129, 134, 138, 142,
                145, 148, 150);

        for (int towns = 0; towns <= 20; towns++) {
            PlayerMoneyImpl money = new PlayerMoneyImpl(PlayerColor.BLUE, 0);
            money.receiveMoney(towns);
            assertEquals("towns=" + towns, expected.get(towns).intValue(), money.currentMoney());
        }
    }

    @Test
    public void zeroSuppliedTownsStillPaysTheMinimum() {
        PlayerMoneyImpl money = new PlayerMoneyImpl(PlayerColor.BLUE, 0);

        money.receiveMoney(0);

        assertEquals(10, money.currentMoney());
    }

    @Test
    public void receiveMoneyAddsToTheCurrentBalance() {
        PlayerMoneyImpl money = new PlayerMoneyImpl(PlayerColor.RED, 5);

        money.receiveMoney(0);

        assertEquals(15, money.currentMoney());
    }

    @Test
    public void checksAndSpendsExactAmounts() {
        PlayerMoneyImpl money = new PlayerMoneyImpl(PlayerColor.GREEN, 50);

        assertTrue(money.hasEnoughMoney(50));
        assertFalse(money.hasEnoughMoney(51));
        assertThrows(IllegalArgumentException.class, () -> money.hasEnoughMoney(-1));
        assertEquals(50, money.currentMoney());

        money.spendMoney(50);
        assertEquals(0, money.currentMoney());
    }

    @Test
    public void rejectedSpendLeavesBalanceUnchanged() {
        PlayerMoneyImpl money = new PlayerMoneyImpl(PlayerColor.GREEN, 20);

        assertThrows(IllegalArgumentException.class, () -> money.spendMoney(21));
        assertEquals(20, money.currentMoney());

        assertThrows(IllegalArgumentException.class, () -> money.spendMoney(-1));
        assertEquals(20, money.currentMoney());
    }

    @Test
    public void receiveMoneyRejectsValuesAboveTheRulebookTable() {
        PlayerMoneyImpl money = new PlayerMoneyImpl(PlayerColor.BLACK, 50);

        assertThrows(IllegalArgumentException.class, () -> money.receiveMoney(21));
        assertThrows(IllegalArgumentException.class, () -> money.receiveMoney(-1));
        assertEquals(50, money.currentMoney());
    }

    @Test
    public void serializesColorAndCurrentMoneyAsJson() {
        PlayerMoneyImpl money = new PlayerMoneyImpl(PlayerColor.YELLOW, 73);

        JSONObject state = new JSONObject(money.toString());

        assertEquals("YELLOW", state.getString("color"));
        assertEquals(73, state.getInt("currentMoney"));
    }
}
