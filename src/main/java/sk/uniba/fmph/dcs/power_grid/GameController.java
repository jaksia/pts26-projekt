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

    Optional<RequestError> selectPowerPlantToBid(PlayerColor player, PowerPlantNumber ppn, int firstBid);

    Optional<RequestError> doNotWantPowerPlant(PlayerColor player);

    Optional<RequestError> bidForCurrentPowerPlant(PlayerColor player, int bid);

    Optional<RequestError> doNotBidForCurrentPowerPlant(PlayerColor player);

    Optional<RequestError> removePowerPlant(PlayerColor player, PowerPlantNumber ppn, List<Resource> resources);

    Optional<RequestError> buyResources(PlayerColor player, List<Resource> resources);

    Optional<RequestError> buyHouses(PlayerColor player, List<String> townNames);

    Optional<RequestError> usePowerPlants(PlayerColor player, List<PowerPlantNumber> ppns,
            List<Resource> resourcesToBurn);

    String getState();
}
