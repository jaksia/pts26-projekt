package sk.uniba.fmph.dcs.power_grid;

import java.util.List;

/**
 * Default implementation of a player's money.
 */
public final class PlayerMoneyImpl implements PlayerMoney {

    public static final int STARTING_MONEY = 50;

    private static final List<Integer> PAYMENTS = List.of(10, 22, 33, 44, 54, 64, 73, 82, 90, 98, 105, 112, 118, 124,
            129, 134, 138, 142, 145, 148, 150);

    private final PlayerColor color;
    private int currentMoney;

    public PlayerMoneyImpl(final PlayerColor color) {
        this(color, STARTING_MONEY);
    }

    public PlayerMoneyImpl(final PlayerColor color, final int startingMoney) {
        if (color == null) {
            throw new IllegalArgumentException("color must not be null");
        }
        if (startingMoney < 0) {
            throw new IllegalArgumentException("startingMoney must not be negative");
        }
        this.color = color;
        this.currentMoney = startingMoney;
    }

    @Override
    public PlayerColor color() {
        return color;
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
        if (numberOfTowns < 0 || numberOfTowns >= PAYMENTS.size()) {
            throw new IllegalArgumentException("numberOfTowns must be between 0 and 20");
        }
        currentMoney += PAYMENTS.get(numberOfTowns);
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
        return "{\"color\":\"" + color.name() + "\",\"currentMoney\":" + currentMoney + "}";
    }
}
