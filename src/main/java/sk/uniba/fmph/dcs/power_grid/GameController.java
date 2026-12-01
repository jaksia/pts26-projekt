package sk.uniba.fmph.dcs.power_grid;

import java.util.List;
import java.util.Optional;

/**
 * Coordinates the phases of a Power Grid game.
 * <p>
 * After every completed atomic bidding action, including one that ends the auction phase, the controller checks the
 * acting player's {@link PlayerBoardFacade#isAbovePowerPlantLimit()} flag. If it is set, the controller accepts only
 * {@link #removePowerPlant(PlayerColor, PowerPlantNumber, List)} from that player until the flag clears; further
 * auction actions or the next phase are blocked meanwhile. The newly won plant is not a valid removal choice.
 * </p>
 */
public interface GameController {

    /**
     * Returns the number of players in this game.
     *
     * @return the number of players
     */
    int numberOfPlayers();

    Optional<RequestError> selectPowerPlantToBid(PlayerColor player, PowerPlantNumber ppn, int firstBid);

    Optional<RequestError> doNotWantPowerPlant(PlayerColor player);

    Optional<RequestError> bidForCurrentPowerPlant(PlayerColor player, int bid);

    Optional<RequestError> doNotBidForCurrentPowerPlant(PlayerColor player);

    Optional<RequestError> removePowerPlant(PlayerColor player, PowerPlantNumber ppn, List<Resource> resources);

    Optional<RequestError> buyResources(PlayerColor player, List<Resource> resources);

    Optional<RequestError> buyHouses(PlayerColor player, List<String> townNames);

    Optional<RequestError> usePowerPlants(PlayerColor player, List<PowerPlantNumber> ppns,
            List<Resource> resourcesToBurn);

    /**
     * Returns a JSON object string describing the current game state.
     * <p>
     * The keys {@code gamePhase}, {@code step}, {@code playerOrder}, {@code map}, {@code areas},
     * {@code resourceMarket}, {@code towns}, {@code powerPlantMarket} and {@code players} are always present. While a
     * phase is active, the state also contains a {@code phaseState} JSON object. At {@code GAME_END},
     * {@code phaseState} is omitted and {@code gameResult} is an array of winning colour names instead. Before the
     * first move ({@code NOT_STARTED}) every section is empty and neither {@code phaseState} nor {@code gameResult} is
     * present.
     * </p>
     *
     * @return the serialized game state
     */
    String getState();
}
