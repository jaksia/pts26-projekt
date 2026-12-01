package sk.uniba.fmph.dcs.power_grid;

/**
 * A player's money.
 */
public interface PlayerMoney {

    /**
     * Returns the player's current balance.
     *
     * @return the available amount of money
     */
    int currentMoney();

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
     * Credits the income earned from a number of supplied towns. The implementation converts the town count to money
     * using the payment table from the payment summary card (rulebook p. 6; 0 towns still pay 10).
     * <p>
     * The caller passes the number of towns actually supplied, never more than the player has built. Surplus
     * electricity is wasted and is not paid for (rulebook p. 6). The board facade applies this clamp.
     * </p>
     *
     * @param numberOfTowns
     *            the number of supplied towns, not the amount of money
     */
    void receiveMoney(int numberOfTowns);

    /**
     * Spends money from the player's balance.
     *
     * @param amount
     *            the amount to spend
     */
    void spendMoney(int amount);
}
