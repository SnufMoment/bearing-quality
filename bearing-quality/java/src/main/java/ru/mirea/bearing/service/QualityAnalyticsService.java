package ru.mirea.bearing.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.TreeMap;
import ru.mirea.bearing.model.DefectType;
import ru.mirea.bearing.model.Inspection;
import ru.mirea.bearing.model.ParetoRow;
import ru.mirea.bearing.model.ProblemLot;
import ru.mirea.bearing.model.TypeQuality;
import ru.mirea.bearing.repository.InspectionRepository;

/** Алгоритмы А5 и А6: проблемные партии и отчёт по качеству за период. */
public class QualityAnalyticsService {
    private static final Comparator<ProblemLot> BY_EXCESS =
        Comparator.comparingDouble(ProblemLot::excess).reversed()
                  .thenComparingLong(ProblemLot::inspectionId);

    private final InspectionRepository inspections;
    private final Map<String, DefectType> defectTypes;

    public QualityAnalyticsService(InspectionRepository inspections,
                                   Map<String, DefectType> defectTypes) {
        this.inspections = inspections;
        this.defectTypes = defectTypes;
    }

    /** А5: проверки с долей брака выше нормы; top &lt;= 0 - все. O(N log t). */
    public List<ProblemLot> problemLots(LocalDate from, LocalDate to, int top) {
        PriorityQueue<ProblemLot> heap = new PriorityQueue<>(BY_EXCESS.reversed());
        for (Inspection i : inspections.findByPeriod(from, to)) {
            double allowed = i.getLot().getType().allowedRate();
            if (i.rate() > allowed) {
                heap.add(new ProblemLot(i.getId(), i.getLot().getId(),
                    i.getLot().getType().code(), i.rate(), i.rate() / allowed));
                if (top > 0 && heap.size() > top) {
                    heap.poll();
                }
            }
        }
        List<ProblemLot> result = new ArrayList<>(heap);
        result.sort(BY_EXCESS);
        return result;
    }

    /** А6: итоги по типам подшипников за период. */
    public List<TypeQuality> byType(LocalDate from, LocalDate to) {
        Map<String, int[]> totals = new TreeMap<>();
        Map<String, Double> allowed = new TreeMap<>();
        for (Inspection i : inspections.findByPeriod(from, to)) {
            String code = i.getLot().getType().code();
            int[] t = totals.computeIfAbsent(code, k -> new int[3]);
            t[0]++;
            t[1] += i.getInspected();
            t[2] += i.getDefective();
            allowed.put(code, i.getLot().getType().allowedRate());
        }
        List<TypeQuality> result = new ArrayList<>();
        totals.forEach((code, t) -> result.add(new TypeQuality(code, t[0], t[1], t[2], allowed.get(code))));
        return result;
    }

    /** А6: таблица Парето по видам дефектов; класс A - накопленная доля до level. */
    public List<ParetoRow> pareto(LocalDate from, LocalDate to, double level) {
        Map<String, Integer> counts = new TreeMap<>();
        for (Inspection i : inspections.findByPeriod(from, to)) {
            i.getDefects().forEach((code, n) -> counts.merge(code, n, Integer::sum));
        }
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(Map.Entry.<String, Integer>comparingByValue().reversed()
                             .thenComparing(Map.Entry.comparingByKey()));
        List<ParetoRow> rows = new ArrayList<>();
        int cumulative = 0;
        for (Map.Entry<String, Integer> e : sorted) {
            double before = (double) cumulative / total;
            cumulative += e.getValue();
            rows.add(new ParetoRow(e.getKey(), defectTypes.get(e.getKey()).name(), e.getValue(),
                (double) e.getValue() / total, (double) cumulative / total,
                before < level ? 'A' : 'B'));
        }
        return rows;
    }
}
