package ru.mirea.bearing.repository;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import ru.mirea.bearing.model.ProductionLot;

/** Хранилище партий с учётом загрузки участков по датам. */
public class LotRepository extends InMemoryRepository<ProductionLot> {
    private final Map<String, Map<LocalDate, Integer>> load = new HashMap<>();

    @Override
    public void save(ProductionLot lot) {
        super.save(lot);
        load.computeIfAbsent(lot.getLine(), k -> new HashMap<>())
            .merge(lot.getDate(), lot.getSize(), Integer::sum);
    }

    /** Число изделий, уже запланированных на участок в указанную дату. */
    public int loadOf(String line, LocalDate date) {
        return load.getOrDefault(line, Map.of()).getOrDefault(date, 0);
    }
}
