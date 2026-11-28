package ru.mirea.bearing.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import ru.mirea.bearing.exception.ValidationException;

/** Позиция заказа: тип подшипника и количество; хранит сформированные партии. */
public class OrderItem extends AbstractEntity {
    private final Order order;
    private final BearingType type;
    private final int quantity;
    private final List<ProductionLot> lots = new ArrayList<>();

    public OrderItem(long id, Order order, BearingType type, int quantity) {
        super(id);
        if (quantity <= 0) {
            throw new ValidationException("Количество в позиции должно быть больше 0");
        }
        this.order = order;
        this.type = type;
        this.quantity = quantity;
    }

    public Order getOrder() {
        return order;
    }

    public BearingType getType() {
        return type;
    }

    public int getQuantity() {
        return quantity;
    }

    public List<ProductionLot> getLots() {
        return Collections.unmodifiableList(lots);
    }

    void addLot(ProductionLot lot) {
        lots.add(lot);
    }
}
