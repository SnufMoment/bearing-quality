package ru.mirea.bearing.model;

import java.time.LocalDate;
import java.util.Map;

/** Выборочный контроль по плану ГОСТ Р ИСО 2859-1. */
public class SampleInspection extends Inspection {
    private static final AcceptanceRule RULE = new SampleAcceptanceRule();

    public SampleInspection(long id, ProductionLot lot, String inspector, LocalDate date,
                            int inspected, Map<String, Integer> defects) {
        super(id, lot, inspector, date, inspected, defects);
    }

    @Override
    public int requiredQuantity(SamplingPlan plan) {
        return plan.sampleSize();
    }

    @Override
    protected AcceptanceRule rule() {
        return RULE;
    }

    @Override
    public String kind() {
        return "выборочный";
    }
}
