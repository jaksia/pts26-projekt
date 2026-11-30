package sk.uniba.fmph.dcs.power_grid;

/**
 * Minimal stand-in for a player's wallet.
 * <p>
 * Income is credited as one Elektro per supplied city because the payment table belongs to the (not yet implemented)
 * towns component. Spending is only applied when the balance covers it.
 * </p>
 */
public final class PlaceholderPlayerMoney implements PlayerMoney {

    /** The starting balance used by the controller when it builds a new game. */
    public static final int START_MONEY = 50;

    private int money;

    /**
     * Creates a wallet with the standard starting balance.
     */
    public PlaceholderPlayerMoney() {
        this(START_MONEY);
    }

    /**
     * Creates a wallet with a custom starting balance.
     *
     * @param initialMoney
     *            the initial amount of Elektro
     */
    public PlaceholderPlayerMoney(final int initialMoney) {
        this.money = initialMoney;
    }

    @Override
    public boolean hasEnoughMoney(final int amount) {
        return money >= amount;
    }

    @Override
    public void receiveMoney(final int numberOfTowns) {
        money += numberOfTowns;
    }

    @Override
    public void spendMoney(final int amount) {
        if (hasEnoughMoney(amount)) {
            money -= amount;
        }
    }

    @Override
    public int getMoney() {
        return money;
    }
}
