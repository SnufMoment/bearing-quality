package ru.mirea.bearing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import ru.mirea.bearing.exception.InvalidStateException;
import ru.mirea.bearing.exception.ValidationException;
import ru.mirea.bearing.model.FullInspection;
import ru.mirea.bearing.model.Inspection;
import ru.mirea.bearing.model.LotStatus;
import ru.mirea.bearing.model.Order;
import ru.mirea.bearing.model.OrderStatus;
import ru.mirea.bearing.model.ProductionLot;
import ru.mirea.bearing.model.SampleAcceptanceRule;
import ru.mirea.bearing.model.SortingAcceptanceRule;

/** Тесты алгоритмов А3 (регистрация проверки) и А4 (решение по партии). */
public class InspectionAndDecisionTest {
    private static final LocalDate DAY = LocalDate.of(2026, 11, 2);
    private QualityControlSystem system;
    private Order order;
    private ProductionLot lot;
    private RecordingListener listener;

    @Before
    public void setUp() {
        system = QualityControlSystem.demo();
        listener = new RecordingListener();
        system.inspection().addListener(listener);
        order = system.registerOrder("З-1", "ООО «Тест»", LocalDate.of(2026, 11, 6));
        lot = system.planning().plan(system.addItem(order, "205", 1000), "Л1", 8000, DAY).get(0);
        lot.markProduced();
    }

    private Inspection inspect(int n, Map<String, Integer> defects) {
        return system.inspection().register(lot, "К", DAY, n, defects);
    }

    @Test
    public void rateAndGoodAreCalculated() {
        Inspection i = inspect(80, Map.of("D01", 1, "D02", 0));
        assertEquals(1, i.getDefective());
        assertEquals(79, i.good());
        assertEquals(0.0125, i.rate(), 1e-9);
        assertEquals(Map.of("D01", 1), i.getDefects());
    }

    @Test(expected = ValidationException.class)
    public void sampleTooSmall() {
        inspect(79, Map.of());
    }

    @Test(expected = ValidationException.class)
    public void moreDefectiveThanInspected() {
        inspect(80, Map.of("D01", 50, "D02", 31));
    }

    @Test(expected = ValidationException.class)
    public void unknownDefect() {
        inspect(80, Map.of("X99", 1));
    }

    @Test(expected = ValidationException.class)
    public void moreThanLotSize() {
        inspect(1001, Map.of());
    }

    @Test
    public void rulesBoundaries() {
        SampleAcceptanceRule sample = new SampleAcceptanceRule();
        SortingAcceptanceRule sorting = new SortingAcceptanceRule();
        assertEquals(LotStatus.ACCEPTED, sample.decide(0.010, 0.010));
        assertEquals(LotStatus.REWORK, sample.decide(0.011, 0.010));
        assertEquals(LotStatus.REWORK, sample.decide(0.030, 0.010));
        assertEquals(LotStatus.REJECTED, sample.decide(0.031, 0.010));
        assertEquals(LotStatus.ACCEPTED, sorting.decide(0.030, 0.010));
        assertEquals(LotStatus.REJECTED, sorting.decide(0.031, 0.010));
    }

    @Test
    public void reworkThenAcceptAndShip() {
        assertEquals(LotStatus.REWORK, system.inspection().decide(inspect(80, Map.of("D02", 2))));
        Inspection full = inspect(1000, Map.of("D02", 12));
        assertTrue(full instanceof FullInspection);
        assertEquals(LotStatus.ACCEPTED, system.inspection().decide(full));
        assertEquals(988, lot.getAcceptedQuantity());
        assertEquals(OrderStatus.READY, order.getStatus());
        order.ship();
        assertEquals(LotStatus.SHIPPED, lot.getStatus());
        assertEquals(2, listener.received.size());
    }

    @Test(expected = ValidationException.class)
    public void reworkRequiresFullInspection() {
        system.inspection().decide(inspect(80, Map.of("D02", 2)));
        inspect(80, Map.of());
    }

    @Test
    public void rejectedLotReplansOrder() {
        assertEquals(LotStatus.REJECTED, system.inspection().decide(inspect(80, Map.of("D03", 3))));
        assertEquals(OrderStatus.REPLAN, order.getStatus());
    }

    @Test(expected = InvalidStateException.class)
    public void rejectedOrderCannotBeShipped() {
        system.inspection().decide(inspect(80, Map.of("D03", 3)));
        order.ship();
    }

    @Test(expected = InvalidStateException.class)
    public void invalidTransition() {
        system.inspection().decide(inspect(80, Map.of()));
        lot.markProduced();
    }
}
