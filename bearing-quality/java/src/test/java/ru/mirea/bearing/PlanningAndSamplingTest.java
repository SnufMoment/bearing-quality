package ru.mirea.bearing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import ru.mirea.bearing.exception.CapacityException;
import ru.mirea.bearing.exception.InvalidStateException;
import ru.mirea.bearing.exception.ValidationException;
import ru.mirea.bearing.model.Order;
import ru.mirea.bearing.model.OrderItem;
import ru.mirea.bearing.model.ProductionLot;
import ru.mirea.bearing.model.SamplingPlan;
import ru.mirea.bearing.service.Iso2859LevelTwo;
import ru.mirea.bearing.service.LotPlanningService;

/** Тесты алгоритмов А1 (партии) и А2 (объём выборки). */
public class PlanningAndSamplingTest {
    private static final LocalDate DAY = LocalDate.of(2026, 11, 2);
    private QualityControlSystem system;
    private Order order;

    @Before
    public void setUp() {
        system = QualityControlSystem.demo();
        order = system.registerOrder("З-1", "ООО «Тест»", LocalDate.of(2026, 11, 6));
    }

    @Test
    public void splitGivesNearlyEqualLots() {
        assertEquals(List.of(3334, 3333, 3333), LotPlanningService.split(10000, 4000));
        assertEquals(List.of(500), LotPlanningService.split(500, 4000));
        assertEquals(List.of(4000, 4000), LotPlanningService.split(8000, 4000));
    }

    @Test
    public void planRespectsLineCapacity() {
        OrderItem item = system.addItem(order, "205", 10000);
        List<ProductionLot> lots = system.planning().plan(item, "Л1", 8000, DAY);
        assertEquals(DAY, lots.get(0).getDate());
        assertEquals(DAY, lots.get(1).getDate());
        assertEquals(DAY.plusDays(1), lots.get(2).getDate());
    }

    @Test
    public void lateLotIsMarked() {
        Order urgent = system.registerOrder("З-2", "А", DAY);
        OrderItem item = system.addItem(urgent, "205", 10000);
        List<ProductionLot> lots = system.planning().plan(item, "Л1", 4000, DAY);
        assertFalse(lots.get(0).isLate());
        assertTrue(lots.get(2).isLate());
    }

    @Test(expected = InvalidStateException.class)
    public void planTwiceIsRejected() {
        OrderItem item = system.addItem(order, "205", 1000);
        system.planning().plan(item, "Л1", 8000, DAY);
        system.planning().plan(item, "Л1", 8000, DAY);
    }

    @Test(expected = CapacityException.class)
    public void lotLargerThanCapacity() {
        OrderItem item = system.addItem(order, "205", 10000);
        system.planning().plan(item, "Л1", 3000, DAY);
    }

    @Test(expected = ValidationException.class)
    public void unknownBearingType() {
        system.addItem(order, "999", 10);
    }

    @Test(expected = ValidationException.class)
    public void zeroQuantity() {
        system.addItem(order, "205", 0);
    }

    @Test
    public void samplingBoundaries() {
        Iso2859LevelTwo std = new Iso2859LevelTwo();
        assertEquals(new SamplingPlan('H', 50, false), std.planFor(500));
        assertEquals(new SamplingPlan('J', 80, false), std.planFor(501));
        assertEquals(new SamplingPlan('K', 125, false), std.planFor(3200));
        assertEquals(new SamplingPlan('L', 200, false), std.planFor(3201));
        assertEquals(new SamplingPlan('Q', 1250, false), std.planFor(600000));
    }

    @Test
    public void smallLotFullInspection() {
        Iso2859LevelTwo std = new Iso2859LevelTwo();
        assertEquals(new SamplingPlan('A', 2, true), std.planFor(2));
        assertEquals(new SamplingPlan('A', 2, false), std.planFor(5));
    }

    @Test(expected = ValidationException.class)
    public void lotOfOneIsInvalid() {
        new Iso2859LevelTwo().planFor(1);
    }
}
