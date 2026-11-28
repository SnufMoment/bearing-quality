package ru.mirea.bearing.model;

import java.time.LocalDate;
import java.util.Map;

/** Сплошная разбраковка партии, направленной на доработку. */
public class FullInspection extends Inspection {
    private static final AcceptanceRule RULE = new SortingAcceptanceRule();

    public FullInspection(long id, ProductionLot lot, String inspector, LocalDate date,
                          int inspected, Map<String, Integer> defects) {
        super(id, lot, inspector, date, inspected, defects);
    }

    @Override
    public int requiredQuantity(SamplingPlan plan) {
        return getLot().getSize();
    }

    @Override
    protected AcceptanceRule rule() {
        return RULE;
    }

    @Override
    public String kind() {
        return "сплошной";
    }
}
