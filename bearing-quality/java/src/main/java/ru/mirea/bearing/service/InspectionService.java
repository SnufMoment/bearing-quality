package ru.mirea.bearing.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import ru.mirea.bearing.exception.InvalidStateException;
import ru.mirea.bearing.exception.ValidationException;
import ru.mirea.bearing.model.DefectType;
import ru.mirea.bearing.model.FullInspection;
import ru.mirea.bearing.model.Inspection;
import ru.mirea.bearing.model.LotStatus;
import ru.mirea.bearing.model.ProductionLot;
import ru.mirea.bearing.model.SampleInspection;
import ru.mirea.bearing.model.SamplingPlan;
import ru.mirea.bearing.repository.InspectionRepository;

/** Алгоритмы А2-А4: план контроля, регистрация проверки и решение по партии. */
public class InspectionService {
    private final SamplingStandard standard;
    private final InspectionRepository inspections;
    private final Map<String, DefectType> defectTypes;
    private final List<QualityListener> listeners = new ArrayList<>();

    public InspectionService(SamplingStandard standard, InspectionRepository inspections,
                             Map<String, DefectType> defectTypes) {
        this.standard = standard;
        this.inspections = inspections;
        this.defectTypes = defectTypes;
    }

    public void addListener(QualityListener listener) {
        listeners.add(listener);
    }

    public SamplingPlan planFor(ProductionLot lot) {
        return standard.planFor(lot.getSize());
    }

    /** А3: проверяет корректность данных и создаёт проверку нужного вида. O(q). */
    public Inspection register(ProductionLot lot, String inspector, LocalDate date,
                               int inspected, Map<String, Integer> defects) {
        if (!lot.getStatus().inspectable()) {
            throw new InvalidStateException(
                "Партия " + lot.getId() + " в статусе " + lot.getStatus() + " не проверяется");
        }
        if (inspected > lot.getSize()) {
            throw new ValidationException("Проверено больше изделий, чем в партии");
        }
        int defective = 0;
        for (Map.Entry<String, Integer> e : defects.entrySet()) {
            if (!defectTypes.containsKey(e.getKey())) {
                throw new ValidationException("Неизвестный вид дефекта " + e.getKey());
            }
            if (e.getValue() < 0) {
                throw new ValidationException("Число дефектных изделий отрицательно");
            }
            defective += e.getValue();
        }
        if (defective > inspected) {
            throw new ValidationException("Дефектных изделий больше, чем проверено");
        }
        long id = inspections.nextId();
        Inspection inspection = lot.getStatus() == LotStatus.REWORK
            ? new FullInspection(id, lot, inspector, date, inspected, defects)
            : new SampleInspection(id, lot, inspector, date, inspected, defects);
        int required = inspection.requiredQuantity(planFor(lot));
        if (inspected < required) {
            throw new ValidationException(
                "Проверено " + inspected + " шт., требуется не менее " + required);
        }
        inspections.save(inspection);
        return inspection;
    }

    /** А4: решение по партии и уведомление подписчиков. */
    public LotStatus decide(Inspection inspection) {
        LotStatus decision = inspection.decide();
        listeners.forEach(listener -> listener.onDecision(inspection));
        return decision;
    }
}
