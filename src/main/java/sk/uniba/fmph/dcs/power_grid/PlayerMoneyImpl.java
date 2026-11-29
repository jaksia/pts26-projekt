package sk.uniba.fmph.dcs.power_grid;

/**
 * A player's Elektro balance.
 * <p>
 * {@link #receiveMoney(int)} takes a number of supplied cities, not an amount of Elektro; the conversion belongs to the
 * wallet so phases can just report how many cities were supplied.
 * </p>
 */
public final class PlayerMoneyImpl implements PlayerMoney {

    private int money;

    /** Creates a wallet with the standard starting balance. */
    public PlayerMoneyImpl() {
        this(50);
    }

    public PlayerMoneyImpl(final int initialMoney) {
        if (initialMoney < 0) {
            throw new IllegalArgumentException("Money may not be negative.");
        }
        this.money = initialMoney;
    }

    @Override
    public boolean hasEnoughMoney(final int amount) {
        return money >= amount;
    }

    @Override
    public void receiveMoney(final int numberOfTowns) {
        if (numberOfTowns < 0) {
            throw new IllegalArgumentException("Number of towns may not be negative.");
        }
        money += numberOfTowns;
    }

    @Override
    public void spendMoney(final int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Amount may not be negative.");
        }
        if (!hasEnoughMoney(amount)) {
            throw new IllegalArgumentException("Not enough money.");
        }
        money -= amount;
    }

    @Override
    public int getMoney() {
        return money;
    }
}
