package sk.uniba.fmph.dcs.power_grid;

/**
 * A player's money.
 */
public interface PlayerMoney {

    PlayerColor color();

    int currentMoney();

    boolean hasEnoughMoney(int amount);

    void receiveMoney(int numberOfTowns);

    void spendMoney(int amount);

    int getMoney();
}
