package sk.uniba.fmph.dcs.power_grid.phases;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import sk.uniba.fmph.dcs.power_grid.PlayerBoardFacade;
import sk.uniba.fmph.dcs.power_grid.PlayerBoardFacadeImpl;
import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Resource;
import sk.uniba.fmph.dcs.power_grid.ResourceMarket;
import sk.uniba.fmph.dcs.power_grid.ResourcePoolImpl;
import sk.uniba.fmph.dcs.power_grid.Towns;
import sk.uniba.fmph.dcs.power_grid.Variant;

/** Real boards and resource components with a fixed-price town test double. */
final class PhaseTestSetup {
    private final FixedPriceTowns towns = new FixedPriceTowns();
    private final ResourceMarket market;
    private final Map<PlayerColor, PlayerBoardFacade> boards = new EnumMap<>(PlayerColor.class);

    PhaseTestSetup(final List<PlayerColor> players) {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of());
        market = new ResourceMarket(pool, List.of(Resource.COAL, Resource.COAL), refillPattern());
        for (PlayerColor player : players) {
            boards.put(player, PlayerBoardFacadeImpl.create(market, pool, towns, 50));
        }
    }

    FixedPriceTowns towns() {
        return towns;
    }

    ResourceMarket market() {
        return market;
    }

    Map<PlayerColor, PlayerBoardFacade> boards() {
        return boards;
    }

    private static Map<Integer, Map<Resource, Integer>> refillPattern() {
        Map<Resource, Integer> refill = Map.of(Resource.COAL, 1, Resource.OIL, 0, Resource.GARBAGE, 0, Resource.URANIUM,
                0);
        return Map.of(1, refill, 2, refill, 3, refill);
    }

    /** Tracks house counts and rejects orders that exceed the supplied budget. */
    static final class FixedPriceTowns implements Towns {
        private final Map<PlayerColor, Integer> houses = new EnumMap<>(PlayerColor.class);

        void setHouses(final PlayerColor player, final int count) {
            houses.put(player, count);
        }

        @Override
        public Variant<Integer, RequestError> buyHouses(final PlayerColor player, final List<String> townNames,
                final int maxMoney) {
            int cost = 10 * townNames.size();
            if (cost > maxMoney) {
                return Variant.failure(new RequestError("Construction exceeds budget"));
            }
            houses.merge(player, townNames.size(), Integer::sum);
            return Variant.success(cost);
        }

        @Override
        public int getNumberOfHouses(final PlayerColor player) {
            return houses.getOrDefault(player, 0);
        }

        @Override
        public int getMaxNumberOfHouses() {
            return houses.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        }

        @Override
        public void startStep2() {
            // Construction prices are fixed in this test double.
        }

        @Override
        public void startStep3() {
            // Construction prices are fixed in this test double.
        }
    }
}
