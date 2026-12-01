package sk.uniba.fmph.dcs.power_grid.phases;

import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

import sk.uniba.fmph.dcs.power_grid.PlayerColor;

/**
 * Builds the serialized state shared by the game phases.
 * <p>
 * The result is a JSON object string with a fixed envelope: phase name, activity flag, turn order, current player, and
 * phase-specific details. Board state belongs to the top-level game state, not to a phase, so it is deliberately
 * omitted here.
 * </p>
 */
final class PhaseStateJson {

    private PhaseStateJson() {
    }

    static String state(final String phase, final boolean active, final List<PlayerColor> turnOrder,
            final PlayerColor currentPlayer) {
        return state(phase, active, turnOrder, currentPlayer, new JSONObject());
    }

    static String state(final String phase, final boolean active, final List<PlayerColor> turnOrder,
            final PlayerColor currentPlayer, final JSONObject details) {
        final JSONObject state = new JSONObject();
        state.put("phase", phase);
        state.put("active", active);

        final JSONArray order = new JSONArray();
        for (PlayerColor color : turnOrder) {
            order.put(color.name());
        }
        state.put("turnOrder", order);
        state.put("currentPlayer", currentPlayer == null ? JSONObject.NULL : currentPlayer.name());
        state.put("details", details);
        return state.toString();
    }
}
