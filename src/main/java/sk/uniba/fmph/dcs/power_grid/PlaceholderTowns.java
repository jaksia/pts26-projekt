package sk.uniba.fmph.dcs.power_grid;

import java.util.Collection;
import java.util.List;

/**
 * Minimal stand-in for the map towns. Building is free and always succeeds; no houses are tracked.
 */
public final class PlaceholderTowns implements Towns {
    public PlaceholderTowns(final Connections connections, final Collection<String> cities) {
    }

    @Override
    public Variant<Integer, RequestError> buyHouses(final PlayerColor player, final List<String> townNames,
            final int maxMoney) {
        return Variant.success(0);
    }

    @Override
    public int getNumberOfHouses(final PlayerColor player) {
        return 0;
    }

    @Override
    public int getMaxNumberOfHouses() {
        return 0;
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
        return "{}";
    }
}
