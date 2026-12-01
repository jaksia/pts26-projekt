package sk.uniba.fmph.dcs.power_grid;

import java.util.List;

/**
 * Owns the houses standing on the map.
 * <p>
 * A town order is checked and priced here: every house has a base price, connecting a newly used city adds the cost
 * reported by {@link Connections}, and the first house of a network still pays the normal 10-Elektro building-space
 * price. The given city order is used as written; it is never reordered to make a cheaper network. A rejected order
 * must leave the board unchanged.
 * </p>
 * <p>
 * The step determines how many different players may have a house in a city: one in Step 1, two in Step 2, and three in
 * Step 3. The price belongs to the house being added, not to the step: the first house costs 10 Elektro, the second 15,
 * and the third 20, so first and second houses can still be built in later steps. The component also enforces the
 * finite house supply and knows whether a city exists.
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
     * Starts step 2; a city may now hold up to two houses from two different players.
     */
    void startStep2();

    /**
     * Starts step 3; a city may now hold up to three houses from three different players.
     */
    void startStep3();

    /**
     * Serializes the houses on the map into a JSON object fragment.
     * <p>
     * Keys are city names in sorted order; values are arrays of player colour names in the order the houses were built.
     * Every known city has an entry, with an empty array when unoccupied. A colour appears at most once per city, so
     * the array length is the total number of houses in that city. Implementations append a player to a city's array
     * only after the purchase succeeds, so rejected orders leave no trace.
     * </p>
     * <p>
     * The result is a raw fragment meant for direct embedding into a larger serialized game state, not a quoted string.
     * It must always be valid JSON and never {@code null}.
     * </p>
     *
     * @return the serialized town state
     */
    String toString();

}
