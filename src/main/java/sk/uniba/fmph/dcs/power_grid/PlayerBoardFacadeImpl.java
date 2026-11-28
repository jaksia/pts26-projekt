package sk.uniba.fmph.dcs.power_grid;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class PlayerBoardFacadeImpl implements PlayerBoardFacade {
    private final PlayerMoney money;
    private final PlayerPowerPlants plants;
    private final PlayerResources resources;

    public PlayerBoardFacadeImpl(final PlayerMoney money, final PlayerPowerPlants plants,
            final PlayerResources resources) {
        Objects.requireNonNull(money, "money can not be null");
        Objects.requireNonNull(plants, "plants can not be null");
        Objects.requireNonNull(resources, "resources can not be null");

        this.money = money;
        this.plants = plants;
        this.resources = resources;
    }

    @Override
    public PowerPlantNumber bestPowerPlantNumber() {
        return plants.bestPowerPlant();
    }

    @Override
    public int outstandingMoney() {
        return money.getMoney();
    }

    @Override
    public void spendMoney(final int amount) {
        money.spendMoney(amount);
    }

    @Override
    public int numberOfConnectableCities() {
        return resources.numberOfConnectableCities();
    }

    @Override
    public boolean hasEnoughMoney(final int amount) {
        return money.hasEnoughMoney(amount);
    }

    @Override
    public boolean receivePowerPlant(final PowerPlant plant, final int price) {
        Objects.requireNonNull(plant, "plant must not be null");
        if (!plants.receivePowerPlant(plant)) {
            return false;
        }
        spendMoney(price);
        return true;
    }

    @Override
    public Optional<RequestError> removePowerPlant(final PowerPlant plant, final List<Resource> removedResources) {
        Objects.requireNonNull(plant, "plant must not be null");
        Objects.requireNonNull(removedResources, "removedResources must not be null");
        if (removedResources.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("removedResources must not contain null values");
        }
        return plants.removePowerPlant(plant.number(), getResourceCounts(removedResources));
    }

    @Override
    public Optional<RequestError> buyResources(final List<Resource> resources) {
        Objects.requireNonNull(resources, "resources must not be null");
        if (resources.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("resources must not contain null values");
        }
        return this.resources.buyResources(resources);
    }

    @Override
    public Optional<RequestError> usePowerPlants(final PlayerColor player, final List<PowerPlantNumber> ppns,
            final List<Resource> resourcesToBurn) {
        validatePowerPlantUse(player, ppns, resourcesToBurn);
        return usePowerPlantsInternal(ppns, resourcesToBurn, true);
    }

    @Override
    public Optional<RequestError> usePowerPlantsForFinalScoring(final PlayerColor player,
            final List<PowerPlantNumber> ppns, final List<Resource> resourcesToBurn) {
        validatePowerPlantUse(player, ppns, resourcesToBurn);
        return usePowerPlantsInternal(ppns, resourcesToBurn, false);
    }

    @Override
    public String state() {
        final Map<Resource, Integer> counts = getResourceCounts(resources.getResources());
        final StringBuilder builder = new StringBuilder("{\"money\":").append(money.getMoney());

        builder.append(",\"resources\":{");
        boolean first = true;
        for (Resource resource : Resource.values()) {
            if (!first) {
                builder.append(',');
            }
            first = false;
            builder.append('"').append(resource.name().toLowerCase(Locale.ROOT)).append("\":")
                    .append(counts.getOrDefault(resource, 0));
        }

        builder.append("},\"powerPlants\":[");
        final List<PowerPlantNumber> numbers = plants.ownedPowerPlantNumbers().stream()
                .sorted(Comparator.comparingInt(PowerPlantNumber::number)).toList();
        for (int i = 0; i < numbers.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(numbers.get(i).number());
        }
        return builder.append("]}").toString();
    }

    private Optional<RequestError> usePowerPlantsInternal(final List<PowerPlantNumber> ppns,
            final List<Resource> resourcesToBurn, final boolean paid) {
        Variant<Integer, RequestError> result = resources.usePowerPlant(ppns, resourcesToBurn);
        switch (result) {
            case Variant.Success<Integer, RequestError> success -> {
                if (paid) {
                    money.receiveMoney(success.value());
                }
                return Optional.empty();
            }
            case Variant.Failure<Integer, RequestError> failure -> {
                return Optional.of(failure.error());
            }
        }
    }

    private static void validatePowerPlantUse(final PlayerColor player, final List<PowerPlantNumber> ppns,
            final List<Resource> resourcesToBurn) {
        Objects.requireNonNull(player, "player must not be null");
        Objects.requireNonNull(ppns, "ppns must not be null");
        if (ppns.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("ppns must not contain null values");
        }
        Objects.requireNonNull(resourcesToBurn, "resourcesToBurn must not be null");
        if (resourcesToBurn.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("resourcesToBurn must not contain null values");
        }
    }

    private static Map<Resource, Integer> getResourceCounts(final List<Resource> resources) {
        Map<Resource, Integer> map = new HashMap<>();
        for (Resource resource : resources) {
            map.merge(resource, 1, Integer::sum);
        }
        return map;
    }
}
