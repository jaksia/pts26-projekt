package sk.uniba.fmph.dcs.power_grid;

import java.util.Optional;

/**
 * Market offering power plants for auction.
 */
public interface PowerPlantMarket {

    Optional<RequestError> canTakePowerPlant(PowerPlantNumber ppn, int price);

    PowerPlant takePowerPlant(PowerPlantNumber ppn);

    void removeDiscountedPowerPlant(int value);

    void removePowerPlantsCheaperThan(int value);

    void prepareNextTurn();

    boolean isStep3Start();

    void startStep2();

    void startStep3();

    /**
     * Serializes the current market rows into a JSON object fragment.
     * <p>
     * The {@code top} array holds the plants currently available for auction, and {@code bottom} holds the future
     * plants, both in left-to-right market order. Entries are power plant numbers. Rows that are empty are reported as
     * empty arrays.
     * </p>
     * <p>
     * The result is a raw fragment meant for direct embedding into a larger serialized game state, not a quoted string.
     * It must always be valid JSON and never {@code null}.
     * </p>
     *
     * @return the serialized power plant market state
     */
    String toString();
}
