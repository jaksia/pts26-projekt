package sk.uniba.fmph.dcs.power_grid;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Converts external requests into internal controller calls.
 * <p>
 * Player ids are 0-based indexes into {@link PlayerColor}; power plant numbers and resource codes are parsed before a
 * request reaches the controller. Bad external input becomes a {@link RequestError} instead of an exception. A
 * successful action returns the controller's serialized state unchanged.
 * </p>
 */
public final class PowerGridGameAdapter implements PowerGridRulesGameInterface {

    private final GameController controller;

    /**
     * Creates an adapter over an existing game controller.
     *
     * @param controller
     *            the controller that receives translated actions
     */
    public PowerGridGameAdapter(final GameController controller) {
        this.controller = Objects.requireNonNull(controller, "controller");
    }

    @Override
    public Variant<SerializedGameState, RequestError> selectPowerPlantToBid(final int playerId,
            final int powerPlantNumber, final int firstBid) {
        return execute(() -> controller.selectPowerPlantToBid(toPlayer(playerId), toPowerPlantNumber(powerPlantNumber),
                firstBid));
    }

    @Override
    public Variant<SerializedGameState, RequestError> doNotWantPowerPlant(final int playerId) {
        return execute(() -> controller.doNotWantPowerPlant(toPlayer(playerId)));
    }

    @Override
    public Variant<SerializedGameState, RequestError> bidForCurrentPowerPlant(final int playerId, final int bid) {
        return execute(() -> controller.bidForCurrentPowerPlant(toPlayer(playerId), bid));
    }

    @Override
    public Variant<SerializedGameState, RequestError> doNotBidForCurrentPowerPlant(final int playerId) {
        return execute(() -> controller.doNotBidForCurrentPowerPlant(toPlayer(playerId)));
    }

    @Override
    public Variant<SerializedGameState, RequestError> removePowerPlant(final int playerId, final int powerPlantNumber,
            final String removedResources) {
        return execute(() -> controller.removePowerPlant(toPlayer(playerId), toPowerPlantNumber(powerPlantNumber),
                toResources(removedResources)));
    }

    @Override
    public Variant<SerializedGameState, RequestError> buyResources(final int playerId, final String resources) {
        return execute(() -> controller.buyResources(toPlayer(playerId), toResources(resources)));
    }

    @Override
    public Variant<SerializedGameState, RequestError> buyHouses(final int playerId, final List<String> townNames) {
        return execute(() -> controller.buyHouses(toPlayer(playerId), toTownNames(townNames)));
    }

    @Override
    public Variant<SerializedGameState, RequestError> usePowerPlants(final int playerId,
            final List<Integer> powerPlantNumbers, final String resourcesToBurn) {
        return execute(() -> controller.usePowerPlants(toPlayer(playerId), toPowerPlants(powerPlantNumbers),
                toResources(resourcesToBurn)));
    }

    /**
     * Runs an action and turns its outcome into an external variant.
     *
     * @param action
     *            action to run after its arguments have been converted
     *
     * @return the serialized state on success, or the error from conversion or the controller
     */
    private Variant<SerializedGameState, RequestError> execute(final Supplier<Optional<RequestError>> action) {
        try {
            final Optional<RequestError> error = action.get();
            if (error.isPresent()) {
                return Variant.failure(error.get());
            }
            return Variant.success(new SerializedGameState(controller.getState()));
        } catch (IllegalArgumentException exception) {
            return Variant.failure(new RequestError(exception.getMessage()));
        }
    }

    /**
     * Converts a 0-based external player id into the matching color.
     *
     * @param playerId
     *            external player id
     *
     * @return the color at that ordinal
     */
    private PlayerColor toPlayer(final int playerId) {
        final PlayerColor[] colors = PlayerColor.values();
        if (playerId < 0 || playerId >= colors.length) {
            throw new IllegalArgumentException("Unknown player id: " + playerId);
        }
        return colors[playerId];
    }

    /**
     * Converts an external plant number into the internal value type.
     *
     * @param number
     *            external power plant number
     *
     * @return the validated power plant number
     */
    private PowerPlantNumber toPowerPlantNumber(final int number) {
        return new PowerPlantNumber(number);
    }

    /**
     * Converts a list of external plant numbers into internal value types.
     *
     * @param numbers
     *            external power plant numbers
     *
     * @return the validated numbers, in the original order
     */
    private List<PowerPlantNumber> toPowerPlants(final List<Integer> numbers) {
        if (numbers == null) {
            throw new IllegalArgumentException("powerPlantNumbers must not be null");
        }
        final List<PowerPlantNumber> converted = new ArrayList<>();
        for (final Integer number : numbers) {
            if (number == null) {
                throw new IllegalArgumentException("powerPlantNumbers must not contain null values");
            }
            converted.add(toPowerPlantNumber(number));
        }
        return converted;
    }

    /**
     * Converts a resource code string into resource tokens.
     *
     * @param encoded
     *            string containing one {@code C}, {@code O}, {@code G} or {@code U} per token
     *
     * @return the resources in the order they appear in the string
     */
    private List<Resource> toResources(final String encoded) {
        if (encoded == null) {
            throw new IllegalArgumentException("resources must not be null");
        }
        final List<Resource> converted = new ArrayList<>();
        for (int i = 0; i < encoded.length(); i++) {
            converted.add(toResource(encoded.charAt(i)));
        }
        return converted;
    }

    /**
     * Converts one resource code into a resource.
     *
     * @param code
     *            external resource code
     *
     * @return the matching resource
     */
    private Resource toResource(final char code) {
        return switch (code) {
            case 'C' -> Resource.COAL;
            case 'O' -> Resource.OIL;
            case 'G' -> Resource.GARBAGE;
            case 'U' -> Resource.URANIUM;
            default -> throw new IllegalArgumentException("Unknown resource code: " + code);
        };
    }

    /**
     * Validates and copies the town names supplied by an external caller.
     *
     * @param townNames
     *            names of towns in which houses should be built
     *
     * @return an immutable copy of the town names
     */
    private List<String> toTownNames(final List<String> townNames) {
        if (townNames == null) {
            throw new IllegalArgumentException("townNames must not be null");
        }
        if (townNames.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("townNames must not contain null values");
        }
        return List.copyOf(townNames);
    }
}
