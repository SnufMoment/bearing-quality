package ru.mirea.bearing.repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import ru.mirea.bearing.model.Inspection;

/** Хранилище проверок с индексом по дате (TreeMap) для выборки за период. */
public class InspectionRepository extends InMemoryRepository<Inspection> {
    private final NavigableMap<LocalDate, List<Inspection>> byDate = new TreeMap<>();

    @Override
    public void save(Inspection inspection) {
        super.save(inspection);
        byDate.computeIfAbsent(inspection.getDate(), k -> new ArrayList<>()).add(inspection);
    }

    /** Проверки за период [from; to]: O(log N + r). */
    public List<Inspection> findByPeriod(LocalDate from, LocalDate to) {
        List<Inspection> result = new ArrayList<>();
        for (Map.Entry<LocalDate, List<Inspection>> e : byDate.subMap(from, true, to, true).entrySet()) {
            result.addAll(e.getValue());
        }
        return result;
    }
}
