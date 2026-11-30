package sk.uniba.fmph.dcs.power_grid.phases;

import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;

import sk.uniba.fmph.dcs.power_grid.PlayerBoardFacade;
import sk.uniba.fmph.dcs.power_grid.PlayerColor;

/**
 * Builds the serialized state shared by the game phases.
 * <p>
 * The result is a JSON object string with a fixed envelope: phase name, activity flag, turn order, current player,
 * phase-specific details, and one board state per player. Board fragments are embedded as JSON objects, not as quoted
 * strings, and players are emitted in enum order for determinism.
 * </p>
 */
final class PhaseStateJson {

    private PhaseStateJson() {
    }

    static String state(final String phase, final boolean active, final List<PlayerColor> turnOrder,
            final PlayerColor currentPlayer, final Map<PlayerColor, PlayerBoardFacade> boards) {
        return state(phase, active, turnOrder, currentPlayer, new JSONObject(), boards);
    }

    static String state(final String phase, final boolean active, final List<PlayerColor> turnOrder,
            final PlayerColor currentPlayer, final JSONObject details,
            final Map<PlayerColor, PlayerBoardFacade> boards) {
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

        final JSONObject players = new JSONObject();
        for (PlayerColor color : PlayerColor.values()) {
            if (boards.containsKey(color)) {
                players.put(color.name(), new JSONObject(boards.get(color).state()));
            }
        }
        state.put("players", players);
        return state.toString();
    }
}
