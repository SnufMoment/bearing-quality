package ru.mirea.bearing.model;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * Проверка партии ОТК. Подклассы задают требуемый объём контроля и правило
 * принятия решения.
 */
public abstract class Inspection extends AbstractEntity {
    private final ProductionLot lot;
    private final String inspector;
    private final LocalDate date;
    private final int inspected;
    private final Map<String, Integer> defects;
    private final int defective;
    private LotStatus decision;

    protected Inspection(long id, ProductionLot lot, String inspector, LocalDate date,
                         int inspected, Map<String, Integer> defects) {
        super(id);
        this.lot = lot;
        this.inspector = inspector;
        this.date = date;
        this.inspected = inspected;
        this.defects = new TreeMap<>(defects);
        this.defects.values().removeIf(count -> count == 0);
        this.defective = this.defects.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** Минимально допустимое число проверенных изделий. */
    public abstract int requiredQuantity(SamplingPlan plan);

    /** Правило принятия решения для данного вида контроля. */
    protected abstract AcceptanceRule rule();

    /** Название вида контроля для отчётов. */
    public abstract String kind();

    /** Применяет правило к доле брака и фиксирует решение в партии. */
    public LotStatus decide() {
        decision = rule().decide(rate(), lot.getType().allowedRate());
        lot.applyDecision(decision, defective);
        return decision;
    }

    public double rate() {
        return (double) defective / inspected;
    }

    public int good() {
        return inspected - defective;
    }

    public ProductionLot getLot() {
        return lot;
    }

    public String getInspector() {
        return inspector;
    }

    public LocalDate getDate() {
        return date;
    }

    public int getInspected() {
        return inspected;
    }

    public int getDefective() {
        return defective;
    }

    public Map<String, Integer> getDefects() {
        return Collections.unmodifiableMap(defects);
    }

    public LotStatus getDecision() {
        return decision;
    }
}
