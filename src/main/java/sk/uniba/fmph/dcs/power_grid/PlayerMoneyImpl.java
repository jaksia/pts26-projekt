package sk.uniba.fmph.dcs.power_grid;

import java.util.List;

/**
 * Default implementation of a player's money.
 */
public final class PlayerMoneyImpl implements PlayerMoney {

    public static final int STARTING_MONEY = 50;

    private static final List<Integer> PAYMENTS = List.of(10, 22, 33, 44, 54, 64, 73, 82, 90, 98, 105, 112, 118, 124,
            129, 134, 138, 142, 145, 148, 150);

    private int currentMoney;

    /** Creates a wallet with the standard starting balance. */
    public PlayerMoneyImpl() {
        this(STARTING_MONEY);
    }

    public PlayerMoneyImpl(final int startingMoney) {
        if (startingMoney < 0) {
            throw new IllegalArgumentException("startingMoney must not be negative");
        }
        this.currentMoney = startingMoney;
    }

    @Override
    public int currentMoney() {
        return currentMoney;
    }

    @Override
    public boolean hasEnoughMoney(final int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("amount must not be negative");
        }
        return currentMoney >= amount;
    }

    @Override
    public void receiveMoney(final int numberOfTowns) {
        if (numberOfTowns < 0) {
            throw new IllegalArgumentException("numberOfTowns must not be negative");
        }
        // The payment table ends at 20 towns / 150 Elektro (rulebook p. 6). Normal play cannot exceed it (the
        // game-end thresholds are 14-18 towns, p. 8), so clamp defensively instead of throwing from a public operation.
        final long updated = (long) currentMoney + PAYMENTS.get(Math.min(numberOfTowns, PAYMENTS.size() - 1));
        if (updated > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Money balance overflow");
        }
        currentMoney = (int) updated;
    }

    @Override
    public void spendMoney(final int amount) {
        if (!hasEnoughMoney(amount)) {
            throw new IllegalArgumentException("Not enough money");
        }
        currentMoney -= amount;
    }

    @Override
    public String toString() {
        return "{\"currentMoney\":" + currentMoney + "}";
    }
}
