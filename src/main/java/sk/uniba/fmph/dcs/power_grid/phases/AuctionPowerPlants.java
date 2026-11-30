package sk.uniba.fmph.dcs.power_grid.phases;

import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.PowerPlantNumber;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Resource;
import sk.uniba.fmph.dcs.power_grid.Variant;

import java.util.List;

/**
 * Phase in which players auction power plants.
 * <p>
 * A winning bid always adds the plant to the acting player's board. After every completed atomic bidding action,
 * including one that returns {@link PhaseStatus#PHASE_ENDS}, the controller checks that player's
 * {@code isAbovePowerPlantLimit()} flag. If it is set, the controller must require
 * {@link #removePowerPlant(PlayerColor, PowerPlantNumber, List)} from that player before accepting another auction
 * action or advancing to the next phase. The removal itself does not advance the auction, and the plant just won cannot
 * be the one removed.
 * </p>
 */
public interface AuctionPowerPlants {

    void startPhase(List<PlayerColor> playerOrder);

    Variant<PhaseStatus, RequestError> selectPowerPlantToBid(PlayerColor player, PowerPlantNumber ppn, int firstBid);

    Variant<PhaseStatus, RequestError> doNotWantPowerPlant(PlayerColor player);

    Variant<PhaseStatus, RequestError> bidForCurrentPowerPlant(PlayerColor player, int bid);

    Variant<PhaseStatus, RequestError> doNotBidForCurrentPowerPlant(PlayerColor player);

    Variant<PhaseStatus, RequestError> removePowerPlant(PlayerColor player, PowerPlantNumber ppn,
            List<Resource> resources);

    String getState();
}
