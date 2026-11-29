package sk.uniba.fmph.dcs.power_grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.json.JSONObject;
import org.junit.Test;

/** Tests for {@link ResourcePoolImpl}. */
public class ResourcePoolImplTest {

    private static JSONObject state(final ResourcePoolImpl pool) {
        return new JSONObject(pool.getStateString());
    }

    @Test
    public void constructorCopiesCountsAndInitializesMissingTypes() {
        Map<Resource, Integer> supply = new EnumMap<>(Resource.class);
        supply.put(Resource.COAL, 3);
        supply.put(Resource.OIL, 2);

        ResourcePoolImpl pool = new ResourcePoolImpl(supply);

        JSONObject state = state(pool);
        assertEquals(3, state.getJSONObject("supply").getInt("coal"));
        assertEquals(2, state.getJSONObject("supply").getInt("oil"));
        assertEquals(0, state.getJSONObject("supply").getInt("garbage"));
        assertEquals(0, state.getJSONObject("supply").getInt("uranium"));
        assertEquals(0, state.getJSONObject("storage").getInt("coal"));
    }

    @Test
    public void takeResourcesReturnsOnlyAvailableTokensInRequestOrder() {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of(Resource.COAL, 2, Resource.OIL, 1));

        List<Resource> taken = pool
                .takeResources(List.of(Resource.COAL, Resource.OIL, Resource.COAL, Resource.GARBAGE));

        assertEquals(List.of(Resource.COAL, Resource.OIL, Resource.COAL), taken);
        assertEquals(0, state(pool).getJSONObject("supply").getInt("coal"));
        assertEquals(0, state(pool).getJSONObject("supply").getInt("oil"));
    }

    @Test
    public void putResourcesRestoresSupplyOnly() {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of(Resource.COAL, 1));
        pool.takeResources(List.of(Resource.COAL));

        pool.putResources(List.of(Resource.COAL, Resource.COAL));

        assertEquals(2, state(pool).getJSONObject("supply").getInt("coal"));
        assertEquals(0, state(pool).getJSONObject("storage").getInt("coal"));
    }

    @Test
    public void storageRequestsAreAllOrNothing() {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of(), Map.of(Resource.URANIUM, 2));

        assertTrue(pool.canTakeResourcesFromStorageSpace(List.of(Resource.URANIUM, Resource.URANIUM)));
        assertFalse(
                pool.canTakeResourcesFromStorageSpace(List.of(Resource.URANIUM, Resource.URANIUM, Resource.URANIUM)));
        assertFalse(pool.canTakeResourcesFromStorageSpace(List.of(Resource.URANIUM, Resource.COAL)));

        assertThrows(IllegalArgumentException.class,
                () -> pool.getFromStorageSpace(List.of(Resource.URANIUM, Resource.URANIUM, Resource.URANIUM)));
        assertEquals(2, state(pool).getJSONObject("storage").getInt("uranium"));

        pool.getFromStorageSpace(List.of(Resource.URANIUM, Resource.URANIUM));
        assertEquals(0, state(pool).getJSONObject("storage").getInt("uranium"));
    }

    @Test
    public void takeResourcesReturnsEmptyListWhenNothingIsAvailable() {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of());

        assertTrue(pool.takeResources(List.of()).isEmpty());
        assertTrue(pool.takeResources(List.of(Resource.COAL)).isEmpty());
        assertEquals(0, state(pool).getJSONObject("supply").getInt("coal"));
    }

    @Test
    public void constructorCopiesInputMaps() {
        Map<Resource, Integer> supply = new EnumMap<>(Resource.class);
        supply.put(Resource.COAL, 4);
        ResourcePoolImpl pool = new ResourcePoolImpl(supply);

        supply.put(Resource.COAL, 99);

        assertEquals(4, state(pool).getJSONObject("supply").getInt("coal"));
    }

    @Test
    public void rejectsNullAndNegativeInputs() {
        assertThrows(IllegalArgumentException.class, () -> new ResourcePoolImpl(Map.of(Resource.COAL, -1)));
        assertThrows(IllegalArgumentException.class, () -> new ResourcePoolImpl(null));
        assertThrows(IllegalArgumentException.class, () -> new ResourcePoolImpl(Map.of()).takeResources(null));
        assertThrows(IllegalArgumentException.class,
                () -> new ResourcePoolImpl(Map.of()).takeResources(Arrays.asList(Resource.COAL, null)));
        assertThrows(IllegalArgumentException.class, () -> new ResourcePoolImpl(Map.of()).putResources(null));
        assertThrows(IllegalArgumentException.class,
                () -> new ResourcePoolImpl(Map.of()).putResources(Arrays.asList(Resource.COAL, null)));

        Map<Resource, Integer> nullKey = new HashMap<>();
        nullKey.put(null, 1);
        assertThrows(IllegalArgumentException.class, () -> new ResourcePoolImpl(nullKey));

        Map<Resource, Integer> nullValue = new HashMap<>();
        nullValue.put(Resource.COAL, null);
        assertThrows(IllegalArgumentException.class, () -> new ResourcePoolImpl(nullValue));
    }

    @Test
    public void constructorRejectsCountsAboveTotalTokens() {
        assertThrows(IllegalArgumentException.class, () -> new ResourcePoolImpl(Map.of(Resource.COAL, 25)));
        assertThrows(IllegalArgumentException.class,
                () -> new ResourcePoolImpl(Map.of(Resource.COAL, 24), Map.of(Resource.COAL, 1)));
        assertThrows(IllegalArgumentException.class, () -> new ResourcePoolImpl(Map.of(Resource.URANIUM, 13)));
        assertThrows(IllegalArgumentException.class, () -> new ResourcePoolImpl(Map.of(), null));
    }

    @Test
    public void rejectNullResourcesOnTheStoragePathsAndLeaveStateUnchanged() {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of(), Map.of(Resource.URANIUM, 1));

        assertThrows(IllegalArgumentException.class, () -> pool.canTakeResourcesFromStorageSpace(null));
        assertThrows(IllegalArgumentException.class,
                () -> pool.canTakeResourcesFromStorageSpace(Arrays.asList(Resource.URANIUM, null)));
        assertThrows(IllegalArgumentException.class, () -> pool.getFromStorageSpace(null));

        assertEquals(1, state(pool).getJSONObject("storage").getInt("uranium"));
    }

    @Test
    public void putResourcesRejectsAMixedOverflowWithoutPartialWrites() {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of(Resource.COAL, 23, Resource.OIL, 24));

        assertThrows(IllegalArgumentException.class, () -> pool.putResources(List.of(Resource.COAL, Resource.OIL)));

        JSONObject state = state(pool);
        assertEquals(23, state.getJSONObject("supply").getInt("coal"));
        assertEquals(24, state.getJSONObject("supply").getInt("oil"));
    }

    @Test
    public void supplyAndStorageCompartmentsAreIndependent() {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of(Resource.COAL, 2), Map.of(Resource.COAL, 1));

        pool.takeResources(List.of(Resource.COAL));

        JSONObject afterTake = state(pool);
        assertEquals(1, afterTake.getJSONObject("supply").getInt("coal"));
        assertEquals(1, afterTake.getJSONObject("storage").getInt("coal"));

        pool.getFromStorageSpace(List.of(Resource.COAL));

        JSONObject afterStorage = state(pool);
        assertEquals(1, afterStorage.getJSONObject("supply").getInt("coal"));
        assertEquals(0, afterStorage.getJSONObject("storage").getInt("coal"));
    }

    @Test
    public void refillUsesTheRealPoolPartiallyWhenTokensAreMissing() {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of(Resource.COAL, 2));
        Map<Resource, Integer> step = new EnumMap<>(Resource.class);
        step.put(Resource.COAL, 5);
        step.put(Resource.OIL, 0);
        step.put(Resource.GARBAGE, 0);
        step.put(Resource.URANIUM, 0);
        ResourceMarket market = new ResourceMarket(pool, List.of(), Map.of(1, step, 2, step, 3, step));

        market.refill();

        // Only the two tokens actually present in the supply are resupplied (rulebook p. 7).
        JSONObject marketState = new JSONObject(market.toString());
        assertEquals(2, marketState.getInt("coal"));
        assertEquals(0, state(pool).getJSONObject("supply").getInt("coal"));
    }

    @Test
    public void stateHasExactlyTheDocumentedShape() {
        JSONObject state = state(new ResourcePoolImpl(Map.of(Resource.OIL, 1), Map.of(Resource.URANIUM, 1)));

        assertEquals(Set.of("supply", "storage"), state.keySet());
        assertEquals(Resource.values().length, state.getJSONObject("supply").keySet().size());
        assertEquals(Set.of("coal", "oil", "garbage", "uranium"), state.getJSONObject("supply").keySet());
        assertEquals(Set.of("coal", "oil", "garbage", "uranium"), state.getJSONObject("storage").keySet());
        assertEquals(1, state.getJSONObject("supply").getInt("oil"));
        assertEquals(1, state.getJSONObject("storage").getInt("uranium"));
    }

    @Test
    public void putResourcesRejectsReturnAboveTotalWithoutChangingState() {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of(Resource.COAL, 23), Map.of(Resource.COAL, 1));

        assertThrows(IllegalArgumentException.class, () -> pool.putResources(List.of(Resource.COAL)));

        assertEquals(23, state(pool).getJSONObject("supply").getInt("coal"));
        assertEquals(1, state(pool).getJSONObject("storage").getInt("coal"));
    }

    @Test
    public void resourceMarketEmbedsValidPoolJson() {
        ResourcePoolImpl pool = new ResourcePoolImpl(Map.of(Resource.COAL, 2));
        Map<Resource, Integer> zero = Map.of(Resource.COAL, 0, Resource.OIL, 0, Resource.GARBAGE, 0, Resource.URANIUM,
                0);
        ResourceMarket market = new ResourceMarket(pool, List.of(), Map.of(1, zero, 2, zero, 3, zero));

        JSONObject marketState = new JSONObject(market.toString());
        JSONObject poolState = marketState.getJSONObject("pool");

        assertEquals(2, poolState.getJSONObject("supply").getInt("coal"));
        assertEquals(0, poolState.getJSONObject("storage").getInt("coal"));
    }
}
