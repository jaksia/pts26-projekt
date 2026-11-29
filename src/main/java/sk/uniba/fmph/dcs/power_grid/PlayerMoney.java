package sk.uniba.fmph.dcs.power_grid;

/**
 * A player's money.
 */
public interface PlayerMoney {

    /**
     * Checks whether the player can afford an amount.
     *
     * @param amount
     *            the amount to check
     *
     * @return {@code true} if the player has at least that much money
     */
    boolean hasEnoughMoney(int amount);

    /**
     * Credits the income earned from a number of supplied cities. The implementation converts the city count to money
     * using the payment table kept in Towns.
     *
     * @param numberOfTowns
     *            the number of supplied cities, not the amount of money
     */
    void receiveMoney(int numberOfTowns);

    /**
     * Spends money from the player's balance.
     *
     * @param amount
     *            the amount to spend
     */
    void spendMoney(int amount);

    /**
     * Returns the player's current balance.
     *
     * @return the available amount of money
     */
    int getMoney();
}
