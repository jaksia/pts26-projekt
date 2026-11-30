package sk.uniba.fmph.dcs.power_grid;

import java.util.Objects;

public final class CheckAndBumpStepImpl implements CheckAndBumpStep {
    private final Towns towns;
    private final ResourceMarket resourceMarket;
    private final PowerPlantMarket powerPlantMarket;
    private final int step2Threshold;

    private int step = 1;

    public CheckAndBumpStepImpl(final Towns towns, final ResourceMarket resourceMarket,
            final PowerPlantMarket powerPlantMarket, final int playerCount) {
        Objects.requireNonNull(towns, "towns must not be null");
        Objects.requireNonNull(resourceMarket, "resource market must not be null");
        Objects.requireNonNull(powerPlantMarket, "power plant market must not be null");
        if (playerCount < 3 || playerCount > 6) {
            throw new IllegalArgumentException("Unsupported number of players: " + playerCount);
        }

        this.towns = towns;
        this.resourceMarket = resourceMarket;
        this.powerPlantMarket = powerPlantMarket;
        this.step2Threshold = step2ThresholdFor(playerCount);
    }

    @Override
    public int getStep() {
        return step;
    }

    @Override
    public void checkAndBumpToStep2() {
        if (step != 1) {
            return;
        }

        if (towns.getMaxNumberOfHouses() >= step2Threshold) {
            startStep2();
            return;
        }
    }

    @Override
    public void checkAndBumpToStep3() {
        if (step == 3) {
            return;
        }

        if (step == 1) {
            startStep2();
        }

        towns.startStep3();
        resourceMarket.startStep3();
        powerPlantMarket.startStep3();
        step = 3;
    }

    private void startStep2() {
        towns.startStep2();
        resourceMarket.startStep2();
        powerPlantMarket.startStep2();
        step = 2;
    }

    private static int step2ThresholdFor(final int playerCount) {
        if (playerCount < 2 || playerCount > 6) {
            throw new IllegalArgumentException("Invalid player count: " + playerCount);
        }
        if (playerCount == 6) {
            return 6;
        }

        return 7;
    }
}
