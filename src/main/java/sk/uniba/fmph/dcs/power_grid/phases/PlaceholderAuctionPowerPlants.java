package sk.uniba.fmph.dcs.power_grid.phases;

import java.util.List;

import sk.uniba.fmph.dcs.power_grid.PlayerColor;
import sk.uniba.fmph.dcs.power_grid.PowerPlantNumber;
import sk.uniba.fmph.dcs.power_grid.RequestError;
import sk.uniba.fmph.dcs.power_grid.Resource;
import sk.uniba.fmph.dcs.power_grid.Variant;

/**
 * Minimal stand-in for the auction phase. Every bidding action immediately finishes the phase; no market or board state
 * is changed.
 */
public final class PlaceholderAuctionPowerPlants implements AuctionPowerPlants {

    @Override
    public void startPhase(final List<PlayerColor> playerOrder) {
        // No-op placeholder.
    }

    @Override
    public Variant<PhaseStatus, RequestError> selectPowerPlantToBid(final PlayerColor player,
            final PowerPlantNumber ppn, final int firstBid) {
        return Variant.success(PhaseStatus.PHASE_ENDS);
    }

    @Override
    public Variant<PhaseStatus, RequestError> doNotWantPowerPlant(final PlayerColor player) {
        return Variant.success(PhaseStatus.PHASE_ENDS);
    }

    @Override
    public Variant<PhaseStatus, RequestError> bidForCurrentPowerPlant(final PlayerColor player, final int bid) {
        return Variant.success(PhaseStatus.PHASE_ENDS);
    }

    @Override
    public Variant<PhaseStatus, RequestError> doNotBidForCurrentPowerPlant(final PlayerColor player) {
        return Variant.success(PhaseStatus.PHASE_ENDS);
    }

    @Override
    public Variant<PhaseStatus, RequestError> removePowerPlant(final PlayerColor player, final PowerPlantNumber ppn,
            final List<Resource> resources) {
        return Variant.success(PhaseStatus.PHASE_CONTINUES);
    }

    @Override
    public String getState() {
        return "";
    }
}
