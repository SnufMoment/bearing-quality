package ru.mirea.bearing;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import ru.mirea.bearing.model.Inspection;
import ru.mirea.bearing.model.Order;
import ru.mirea.bearing.model.OrderItem;
import ru.mirea.bearing.model.ParetoRow;
import ru.mirea.bearing.model.ProblemLot;
import ru.mirea.bearing.model.ProductionLot;
import ru.mirea.bearing.model.TypeQuality;
import ru.mirea.bearing.service.ConsoleListener;

/** Демонстрационный сценарий, совпадающий со сценарием процедурной реализации. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        QualityControlSystem s = QualityControlSystem.demo();
        s.inspection().addListener(new ConsoleListener());
        LocalDate day0 = LocalDate.of(2026, 11, 2);
        Order order = s.registerOrder("З-1001", "ООО «Агромаш»", LocalDate.of(2026, 11, 6));
        OrderItem i205 = s.addItem(order, "205", 10000);
        OrderItem i7206 = s.addItem(order, "7206", 3000);
        List<ProductionLot> lots = new ArrayList<>(s.planning().plan(i205, "Л1", 8000, day0));
        lots.addAll(s.planning().plan(i7206, "Л2", 2500, day0));
        lots.forEach(l -> System.out.printf("А1: партия %d, %s, %d шт., %s%n",
            l.getId(), l.getType().code(), l.getSize(), l.getDate()));
        List<Map<String, Integer>> defects = List.of(
            Map.of("D01", 1, "D02", 1), Map.of("D02", 2, "D04", 2, "D01", 1),
            Map.of("D01", 1, "D03", 1), Map.of("D04", 1), Map.of("D03", 3, "D04", 2, "D01", 1));
        for (int k = 0; k < lots.size(); k++) {
            ProductionLot lot = lots.get(k);
            lot.markProduced();
            int n = s.inspection().planFor(lot).sampleSize();
            Inspection rec = s.inspection().register(lot, "Петрова О. В.", lot.getDate(), n, defects.get(k));
            System.out.printf("А2-А4: партия %d, выборка %d (%c), брак %.2f %%, %s%n", lot.getId(), n,
                s.inspection().planFor(lot).codeLetter(), rec.rate() * 100, s.inspection().decide(rec));
        }
        ProductionLot rework = lots.get(1);
        Inspection full = s.inspection().register(rework, "Петрова О. В.", LocalDate.of(2026, 11, 4),
            rework.getSize(), Map.of("D02", 14, "D04", 9, "D01", 4));
        System.out.printf("А3-А4 после разбраковки: брак %.2f %%, %s, годных %d, заказ %s%n",
            full.rate() * 100, s.inspection().decide(full), rework.getAcceptedQuantity(), order.getStatus());
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);
        for (ProblemLot p : s.analytics().problemLots(from, to, 0)) {
            System.out.printf("А5: партия %d, %s, превышение %.2f%n", p.lotId(), p.type(), p.excess());
        }
        for (TypeQuality t : s.analytics().byType(from, to)) {
            System.out.printf("А6: %s, проверено %d, брак %d, %.2f %%%n",
                t.type(), t.inspected(), t.defective(), t.rate() * 100);
        }
        for (ParetoRow r : s.analytics().pareto(from, to, 0.8)) {
            System.out.printf("А6 Парето: %s %d %.1f %% %c%n", r.defect(), r.count(), r.cumulative() * 100,
                r.paretoClass());
        }
    }
}
