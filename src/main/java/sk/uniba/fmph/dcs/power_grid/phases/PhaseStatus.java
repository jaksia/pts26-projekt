package sk.uniba.fmph.dcs.power_grid.phases;

/**
 * Describes what the controller should do after a successful phase action.
 */
public enum PhaseStatus {
    /** Keep the current phase open. */
    PHASE_CONTINUES,
    /** Advance to the next phase. */
    PHASE_ENDS,
    /** The building phase is complete and the final ranking can be calculated. */
    GAME_ENDS
}
