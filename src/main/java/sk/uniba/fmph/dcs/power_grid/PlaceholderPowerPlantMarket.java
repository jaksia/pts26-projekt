package sk.uniba.fmph.dcs.power_grid;

import java.util.List;
import java.util.Optional;

/**
 * Minimal stand-in for the power plant market. It accepts every plant, returns a neutral plant and has no step state.
 */
public final class PlaceholderPowerPlantMarket implements PowerPlantMarket {

    @Override
    public Optional<RequestError> canTakePowerPlant(final PowerPlantNumber ppn, final int price) {
        return Optional.empty();
    }

    @Override
    public PowerPlant takePowerPlant(final PowerPlantNumber ppn) {
        return new PowerPlant(new PowerPlantNumber(3), List.of(), 0, 1);
    }

    @Override
    public void removeDiscountedPowerPlant(final int value) {
        // No-op placeholder.
    }

    @Override
    public void removePowerPlantsCheaperThan(final int value) {
        // No-op placeholder.
    }

    @Override
    public void prepareNextTurn() {
        // No-op placeholder.
    }

    @Override
    public boolean isStep3Start() {
        return false;
    }

    @Override
    public void startStep2() {
        // No-op placeholder.
    }

    @Override
    public void startStep3() {
        // No-op placeholder.
    }

    @Override
    public String toString() {
        return "{\"top\":[],\"bottom\":[]}";
    }
}
