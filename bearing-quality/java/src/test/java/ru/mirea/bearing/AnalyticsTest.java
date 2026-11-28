package ru.mirea.bearing;

import static org.junit.Assert.assertEquals;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import ru.mirea.bearing.model.Inspection;
import ru.mirea.bearing.model.Order;
import ru.mirea.bearing.model.ParetoRow;
import ru.mirea.bearing.model.ProblemLot;
import ru.mirea.bearing.model.ProductionLot;
import ru.mirea.bearing.model.TypeQuality;

/** Тесты алгоритмов А5 (проблемные партии) и А6 (отчёт по качеству). */
public class AnalyticsTest {
    private static final LocalDate DAY = LocalDate.of(2026, 11, 2);
    private QualityControlSystem system;
    private ProductionLot lot205;

    @Before
    public void setUp() {
        system = QualityControlSystem.demo();
        Order order = system.registerOrder("З-1", "А", LocalDate.of(2026, 11, 30));
        lot205 = system.planning().plan(system.addItem(order, "205", 3000), "Л1", 10000, DAY).get(0);
        ProductionLot lot7206 =
            system.planning().plan(system.addItem(order, "7206", 1000), "Л1", 10000, DAY).get(0);
        inspect(lot205, Map.of("D01", 3, "D02", 1));
        inspect(lot7206, Map.of("D04", 1));
    }

    private void inspect(ProductionLot lot, Map<String, Integer> defects) {
        lot.markProduced();
        int n = system.inspection().planFor(lot).sampleSize();
        Inspection i = system.inspection().register(lot, "К", DAY, n, defects);
        system.inspection().decide(i);
    }

    @Test
    public void problemLotsSortedByExcess() {
        List<ProblemLot> rows = system.analytics().problemLots(DAY, DAY, 0);
        assertEquals(1, rows.size());
        assertEquals(lot205.getId(), rows.get(0).lotId());
        assertEquals(3.2, rows.get(0).excess(), 1e-9);
    }

    @Test
    public void problemLotsPeriodFilter() {
        assertEquals(0, system.analytics()
            .problemLots(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 0).size());
    }

    @Test
    public void reportByType() {
        List<TypeQuality> rows = system.analytics().byType(DAY, DAY);
        assertEquals("205", rows.get(0).type());
        assertEquals(125, rows.get(0).inspected());
        assertEquals(4, rows.get(0).defective());
        assertEquals(80, rows.get(1).inspected());
    }

    @Test
    public void paretoClasses() {
        List<ParetoRow> rows = system.analytics().pareto(DAY, DAY, 0.8);
        assertEquals("D01", rows.get(0).defect());
        assertEquals('A', rows.get(1).paretoClass());
        assertEquals('B', rows.get(2).paretoClass());
        assertEquals(1.0, rows.get(2).cumulative(), 1e-9);
    }
}
