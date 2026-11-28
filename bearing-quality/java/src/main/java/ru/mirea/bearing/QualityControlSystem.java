package ru.mirea.bearing;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import ru.mirea.bearing.model.BearingType;
import ru.mirea.bearing.model.DefectType;
import ru.mirea.bearing.model.Order;
import ru.mirea.bearing.repository.InMemoryRepository;
import ru.mirea.bearing.repository.InspectionRepository;
import ru.mirea.bearing.repository.LotRepository;
import ru.mirea.bearing.service.InspectionService;
import ru.mirea.bearing.service.Iso2859LevelTwo;
import ru.mirea.bearing.service.LotPlanningService;
import ru.mirea.bearing.service.QualityAnalyticsService;

/** Корневой объект системы: справочники, хранилища и сервисы. */
public class QualityControlSystem {
    private final Map<String, BearingType> bearingTypes = new LinkedHashMap<>();
    private final Map<String, DefectType> defectTypes = new LinkedHashMap<>();
    private final InMemoryRepository<Order> orders = new InMemoryRepository<>();
    private final LotRepository lots = new LotRepository();
    private final InspectionRepository inspections = new InspectionRepository();
    private final LotPlanningService planning = new LotPlanningService(lots, 60);
    private final InspectionService inspection =
        new InspectionService(new Iso2859LevelTwo(), inspections, defectTypes);
    private final QualityAnalyticsService analytics =
        new QualityAnalyticsService(inspections, defectTypes);
    private long itemSequence;

    /** Система со справочниками демонстрационного сценария. */
    public static QualityControlSystem demo() {
        QualityControlSystem s = new QualityControlSystem();
        s.addBearingType(new BearingType("205", "Шариковый радиальный однорядный 205", 4000, 0.010));
        s.addBearingType(new BearingType("305", "Шариковый радиальный однорядный 305", 3000, 0.010));
        s.addBearingType(new BearingType("7206", "Роликовый конический 7206", 2000, 0.015));
        s.addDefectType(new DefectType("D01", "Отклонение диаметра отверстия"));
        s.addDefectType(new DefectType("D02", "Повышенное радиальное биение"));
        s.addDefectType(new DefectType("D03", "Прижоги и трещины после шлифования"));
        s.addDefectType(new DefectType("D04", "Повышенный уровень вибрации"));
        s.addDefectType(new DefectType("D05", "Коррозия и забоины на поверхности"));
        return s;
    }

    public void addBearingType(BearingType type) {
        bearingTypes.put(type.code(), type);
    }

    public void addDefectType(DefectType type) {
        defectTypes.put(type.code(), type);
    }

    public BearingType bearingType(String code) {
        BearingType type = bearingTypes.get(code);
        if (type == null) {
            throw new ru.mirea.bearing.exception.ValidationException("Неизвестный тип подшипника " + code);
        }
        return type;
    }

    /** Регистрирует заказ; позиции добавляются через {@link #addItem}. */
    public Order registerOrder(String number, String customer, LocalDate due) {
        Order order = new Order(orders.nextId(), number, customer, due);
        orders.save(order);
        return order;
    }

    public ru.mirea.bearing.model.OrderItem addItem(Order order, String typeCode, int quantity) {
        return order.addItem(++itemSequence, bearingType(typeCode), quantity);
    }

    public LotPlanningService planning() {
        return planning;
    }

    public InspectionService inspection() {
        return inspection;
    }

    public QualityAnalyticsService analytics() {
        return analytics;
    }
}
