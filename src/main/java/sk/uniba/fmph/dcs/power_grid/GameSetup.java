package sk.uniba.fmph.dcs.power_grid;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

import sk.uniba.fmph.dcs.power_grid.phases.AuctionPowerPlants;
import sk.uniba.fmph.dcs.power_grid.phases.BuildingHouses;
import sk.uniba.fmph.dcs.power_grid.phases.BuyingResources;
import sk.uniba.fmph.dcs.power_grid.phases.Bureaucracy;
import sk.uniba.fmph.dcs.power_grid.phases.DeterminePlayerOrder;

/**
 * Composition root for one game.
 * <p>
 * Setup chooses the playing zone, builds the shared state and hands the controller only what it needs to run phases.
 * Keeping construction here means the controller never has to know about maps, graphs, resource pools or the private
 * parts of a player board.
 * </p>
 */
public interface GameSetup {

    /**
     * Builds a fresh game; the caller decides when to call this, normally on the first move.
     *
     * @param config
     *            game parameters
     *
     * @return the ready object graph
     */
    Result create(Config config);

    // Everything needed to build a game.
    record Config(int numberOfPlayers, MapGraph map, Set<Integer> areas, Random random) {
        public Config {
            random = Objects.requireNonNull(random, "random");
            areas = areas == null ? null : Set.copyOf(areas);
        }
    }

    // Objects the controller drives or reads while running the game.
    record Result(List<PlayerColor> initialPlayerOrder, String mapName, Set<Integer> areas, DeterminePlayerOrder order,
            AuctionPowerPlants auction, BuyingResources buyingResources, BuildingHouses buildingHouses,
            Bureaucracy bureaucracy, CheckAndBumpStep step, PowerPlantMarket plantMarket, ResourceMarket resourceMarket,
            Map<PlayerColor, PlayerBoardFacade> boards) {
    }
}
