package sk.uniba.fmph.dcs.power_grid.phases;

import sk.uniba.fmph.dcs.power_grid.PlayerColor;

import java.util.List;

/**
 * Determines the player order and the final game result.
 */
public interface DeterminePlayerOrder {

    /**
     * Shuffles the initial order. Subsequent calls sort by connected cities, then highest-numbered owned plant, both
     * descending.
     *
     * @return a copy of the player order, first player first
     */
    List<PlayerColor> reorder();

    /**
     * Ranks players by how many of their connected cities they can power with their remaining fuel, then by remaining
     * money. This calculation does not burn resources or award income.
     *
     * @return the final ranking, winner first
     */
    List<PlayerColor> gameResult();
}
