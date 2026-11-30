package sk.uniba.fmph.dcs.power_grid;

import java.util.List;

/**
 * Owns the houses standing on the map.
 * <p>
 * A town order is checked and priced here: every house has a base price, connecting a newly used city adds the cost
 * reported by {@link Connections}, and the first city of a player's network is free. The given city order is used as
 * written; it is never reordered to make a cheaper network. A rejected order must leave the board unchanged.
 * </p>
 * <p>
 * The per-city house limit depends on the game step. Step 2 still allows one house per city; {@link #startStep3()}
 * raises the limit to two. The component also enforces the finite house supply and knows whether a city exists.
 * </p>
 */
public interface Towns {

    /**
     * Tries to build the requested houses and quotes their total price.
     * <p>
     * The returned integer is the total cost, including connection costs. {@code maxMoney} is the player's currently
     * available money; an order costing more is rejected without building anything. Unknown cities, duplicate cities in
     * one order, exhausted supply and a full city are rejected as well.
     * </p>
     *
     * @param player
     *            the player building the houses
     * @param townNames
     *            city ids in the order the player wants them connected
     * @param maxMoney
     *            the player's available Elektro
     *
     * @return the total cost on success, or the reason the order was rejected
     */
    Variant<Integer, RequestError> buyHouses(PlayerColor player, List<String> townNames, int maxMoney);

    /**
     * Counts all houses the player has built.
     *
     * @param player
     *            the player whose houses are counted
     *
     * @return the player's total number of built houses
     */
    int getNumberOfHouses(PlayerColor player);

    /**
     * Returns the largest number of houses currently built by any player.
     * <p>
     * This is the aggregate form of {@link #getNumberOfHouses(PlayerColor)} used for step transitions: step 2 starts
     * once the leading player reaches the step-2 house threshold. Not to be confused with a getter for the fixed house
     * supply, which is internal to this component and has no getter.
     * </p>
     *
     * @return the highest per-player house count
     */
    int getMaxNumberOfHouses();

    /**
     * Starts step 2; the limit of one house per city is unchanged.
     */
    void startStep2();

    /**
     * Starts step 3, allowing a second house in a city.
     */
    void startStep3();
}
