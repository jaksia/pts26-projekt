package sk.uniba.fmph.dcs.power_grid.phases;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.PlayerBoardFacade;
import sk.uniba.fmph.dcs.power_grid.Towns;

/**
 * Orders players and uses the highest-numbered owned plant to break exact final-score ties.
 */
public final class DeterminePlayerOrderImpl implements DeterminePlayerOrder {

    private final List<PlayerColor> players;
    private final Map<PlayerColor, PlayerBoardFacade> boards;
    private final Towns towns;
    private final Random rng;
    private boolean orderAlreadySet = false;

    /**
     * Creates the ordering phase with a fresh random source for the initial shuffle.
     *
     * @param players
     *            the participating players
     * @param boards
     *            the boards used to read plants, production capacity and money
     * @param towns
     *            the map used to count connected cities
     */
    public DeterminePlayerOrderImpl(final List<PlayerColor> players, final Map<PlayerColor, PlayerBoardFacade> boards,
            final Towns towns) {
        this(players, boards, towns, new Random());
    }

    /**
     * Creates the ordering phase with an injectable random source for the initial shuffle.
     *
     * @param players
     *            the participating players
     * @param boards
     *            the boards used to read plants, production capacity and money
     * @param towns
     *            the map used to count connected cities
     * @param rng
     *            the random source for the initial order
     */
    public DeterminePlayerOrderImpl(final List<PlayerColor> players, final Map<PlayerColor, PlayerBoardFacade> boards,
            final Towns towns, final Random rng) {
        this.players = new ArrayList<>(players);
        this.boards = boards;
        this.towns = towns;
        this.rng = rng;
    }

    @Override
    public List<PlayerColor> reorder() {
        if (!orderAlreadySet) {
            orderAlreadySet = true;
            Collections.shuffle(players, rng);
        } else {
            players.sort(orderComparator());
        }
        return new ArrayList<>(players);
    }

    @Override
    public List<PlayerColor> gameResult() {
        List<PlayerColor> result = new ArrayList<>(players);
        result.sort(resultComparator());
        return result;
    }

    // based on rules returns player order
    private Comparator<PlayerColor> orderComparator() {
        return Comparator.comparingInt(towns::getNumberOfHouses).reversed()
                .thenComparing(Comparator.comparingInt(this::bestPowerPlantNumber).reversed());
    }

    // game result, firstly powered cities, then money, then best power plant number
    // tertiary comparator is just in case the rules fail, there may be case, where powered cities
    // and money are the same, in that moment best power plant number determines the true result
    private Comparator<PlayerColor> resultComparator() {
        return Comparator.comparingInt(this::poweredCities).reversed()
                .thenComparing(Comparator.comparingInt((PlayerColor p) -> boards.get(p).currentMoney()).reversed())
                .thenComparing(Comparator.comparingInt(this::bestPowerPlantNumber).reversed());
    }

    // A player who owns no plant yet has no best number; treat that as the lowest possible tie-breaker.
    private int bestPowerPlantNumber(final PlayerColor player) {
        try {
            return boards.get(player).bestPowerPlantNumber().number();
        } catch (IllegalStateException exception) {
            return 0;
        }
    }

    // cannot supply more houses than built houses
    private int poweredCities(final PlayerColor player) {
        return Math.min(boards.get(player).numberOfSuppliableCities(), towns.getNumberOfHouses(player));
    }
}
