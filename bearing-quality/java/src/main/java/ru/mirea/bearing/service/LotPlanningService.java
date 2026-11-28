package ru.mirea.bearing.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import ru.mirea.bearing.exception.CapacityException;
import ru.mirea.bearing.exception.InvalidStateException;
import ru.mirea.bearing.model.OrderItem;
import ru.mirea.bearing.model.ProductionLot;
import ru.mirea.bearing.repository.LotRepository;

/** Алгоритм А1: формирование партий по позиции заказа и планирование выпуска. */
public class LotPlanningService {
    private final LotRepository lots;
    private final int horizonDays;

    public LotPlanningService(LotRepository lots, int horizonDays) {
        this.lots = lots;
        this.horizonDays = horizonDays;
    }

    /** Делит количество на ceil(q / maxLot) партий, отличающихся не более чем на 1 шт. */
    public static List<Integer> split(int quantity, int maxLot) {
        int k = (quantity + maxLot - 1) / maxLot;
        List<Integer> sizes = new ArrayList<>(k);
        for (int i = 0; i < k; i++) {
            sizes.add(quantity / k + (i < quantity % k ? 1 : 0));
        }
        return sizes;
    }

    /** Ставит каждую партию на первую дату, где хватает мощности участка. O(k + Δ). */
    public List<ProductionLot> plan(OrderItem item, String line, int capacity, LocalDate start) {
        if (!item.getLots().isEmpty()) {
            throw new InvalidStateException("Партии позиции " + item.getId() + " уже сформированы");
        }
        List<Integer> sizes = split(item.getQuantity(), item.getType().maxLot());
        if (sizes.get(0) > capacity) {
            throw new CapacityException("Размер партии превышает мощность участка");
        }
        List<ProductionLot> result = new ArrayList<>();
        LocalDate day = start;
        LocalDate last = start.plusDays(horizonDays);
        for (int size : sizes) {
            while (lots.loadOf(line, day) + size > capacity) {
                day = day.plusDays(1);
                if (day.isAfter(last)) {
                    throw new CapacityException("Нет свободной мощности на горизонте");
                }
            }
            ProductionLot lot = new ProductionLot(lots.nextId(), item, size, line, day);
            lots.save(lot);
            result.add(lot);
        }
        return result;
    }
}
